package io.github.abecedapo.tabiji.rules

/** Raise this whenever the same seed and choices would give a different fight. */
const val RULES_VERSION = 1

const val MAX_PARTICIPANTS = 4

enum class Direction { LEFT, RIGHT, ABOVE }

enum class Choice {
    ATTACK,
    BREAK,
    GUARD,
    POTION,
    BRACE_LEFT,
    BRACE_RIGHT,
    BRACE_ABOVE;

    val braces: Direction?
        get() = when (this) {
            BRACE_LEFT -> Direction.LEFT
            BRACE_RIGHT -> Direction.RIGHT
            BRACE_ABOVE -> Direction.ABOVE
            else -> null
        }
}

/** What the enemy is about to do. It is decided before the players choose. */
sealed interface Intent {
    data class Strike(val seat: Int) : Intent
    data object Sweep : Intent
    data object Harden : Intent

    /** The heavy blow. [wordSeat] is the only phone that shows the direction, and in Japanese. */
    data class Heavy(val direction: Direction, val wordSeat: Int) : Intent
}

enum class Outcome { ONGOING, WON, LOST, ENEMY_LEFT }

data class Fighter(
    val seat: Int,
    val hp: Int,
    val potions: Int,
    val maxHp: Int = 60,
    val attack: Int = 20,
    val defense: Int = 20,
) {
    val standing: Boolean get() = hp > 0
}

data class Enemy(
    val hp: Int,
    val maxHp: Int,
    val stance: Int,
    val maxStance: Int,
    val attack: Int,
    val defense: Int = 15,
    /** Rounds in which hits still land harder after the stance broke. */
    val openRounds: Int = 0,
)

data class FightState(
    val seed: Long,
    val round: Int,
    val randomState: Long,
    val enemy: Enemy,
    val fighters: List<Fighter>,
    val intent: Intent,
    val outcome: Outcome,
) {
    val over: Boolean get() = outcome != Outcome.ONGOING

    /** Seats that still have to choose. A fallen fighter never holds up the round. */
    val activeSeats: List<Int> get() = fighters.filter { it.standing }.map { it.seat }

    /** Short fingerprint of everything that matters. Phones compare it after each round. */
    fun checksum(): String {
        val text = buildString {
            append(RULES_VERSION).append('|').append(seed).append('|').append(round).append('|')
            append(randomState).append('|').append(outcome.name).append('|')
            append(enemy.hp).append(',').append(enemy.stance).append(',').append(enemy.openRounds).append('|')
            fighters.forEach { append(it.seat).append(':').append(it.hp).append(':').append(it.potions).append(';') }
            append('|')
            when (val i = intent) {
                is Intent.Strike -> append("S").append(i.seat)
                Intent.Sweep -> append("W")
                Intent.Harden -> append("H")
                is Intent.Heavy -> append("V").append(i.direction.name).append(i.wordSeat)
            }
        }
        var hash = -0x340d631b7bdddcdbL
        for (c in text) {
            hash = hash xor c.code.toLong()
            hash *= 0x100000001b3L
        }
        return java.lang.Long.toHexString(hash).padStart(16, '0')
    }
}

/** Things that happened in a round, in order. The interface turns them into sentences. */
sealed interface FightEvent {
    data class Hit(val seat: Int, val damage: Int, val critical: Boolean) : FightEvent
    data class StanceHit(val seat: Int, val damage: Int) : FightEvent
    data class StanceBroken(val seat: Int) : FightEvent
    data class Healed(val seat: Int, val amount: Int) : FightEvent
    data class Struck(val seat: Int, val damage: Int, val guarded: Boolean) : FightEvent
    data class BracedRight(val seat: Int, val damage: Int) : FightEvent
    data class BracedWrong(val seat: Int, val damage: Int, val direction: Direction) : FightEvent
    data object EnemyHardened : FightEvent
    data object EnemyStunned : FightEvent
    data class Fell(val seat: Int) : FightEvent
    data class Ended(val outcome: Outcome) : FightEvent
}

data class RoundResult(val round: Int, val state: FightState, val events: List<FightEvent>)

object Fight {
    const val LAST_ROUND = 10
    private const val POTION_HEAL = 28

    /** Enemy strength by group size, set by simulating thousands of fights (see FightTest). */
    private val ENEMY_HP = listOf(58, 126, 195, 265)
    private val ENEMY_ATTACK = listOf(17, 20, 22, 24)

    fun start(seed: Long, participants: Int): FightState {
        require(participants in 1..MAX_PARTICIPANTS) { "1 to $MAX_PARTICIPANTS participants" }
        val random = SeededRandom(seed)
        val hp = ENEMY_HP[participants - 1]
        val stance = 40 + 20 * (participants - 1)
        val fighters = List(participants) { Fighter(seat = it, hp = 60, potions = 2) }
        val intent = nextIntent(round = 1, random, fighters)
        return FightState(
            seed = seed,
            round = 1,
            randomState = random.state,
            enemy = Enemy(hp, maxHp = hp, stance, maxStance = stance, attack = ENEMY_ATTACK[participants - 1]),
            fighters = fighters,
            intent = intent,
            outcome = Outcome.ONGOING,
        )
    }

    fun choicesFor(state: FightState, seat: Int): List<Choice> {
        val fighter = state.fighters[seat]
        if (state.over || !fighter.standing) return emptyList()
        return if (state.intent is Intent.Heavy) {
            listOf(Choice.BRACE_LEFT, Choice.BRACE_ABOVE, Choice.BRACE_RIGHT, Choice.BREAK, Choice.GUARD)
        } else {
            buildList {
                add(Choice.ATTACK)
                add(Choice.BREAK)
                add(Choice.GUARD)
                if (fighter.potions > 0 && fighter.hp < fighter.maxHp) add(Choice.POTION)
            }
        }
    }

    fun isComplete(state: FightState, choices: Map<Int, Choice>): Boolean =
        !state.over && state.activeSeats.all { it in choices }

    /**
     * Plays one round. The order in which choices arrived does not matter: they always apply
     * as potions, stance breaks, attacks, then the enemy, and by seat within each step.
     * A missing or impossible choice counts as a guard.
     */
    fun resolve(state: FightState, choices: Map<Int, Choice>): RoundResult {
        check(!state.over) { "The fight is over" }
        val random = SeededRandom(state.randomState)
        val events = mutableListOf<FightEvent>()
        val fighters = state.fighters.toMutableList()
        var enemy = state.enemy
        val chosen = state.activeSeats.associateWith { seat ->
            choices[seat]?.takeIf { it in choicesFor(state, seat) } ?: Choice.GUARD
        }
        val hardened = state.intent == Intent.Harden

        for ((seat, choice) in chosen) {
            if (choice != Choice.POTION) continue
            val f = fighters[seat]
            val healed = minOf(POTION_HEAL, f.maxHp - f.hp)
            fighters[seat] = f.copy(hp = f.hp + healed, potions = f.potions - 1)
            events += FightEvent.Healed(seat, healed)
        }

        var stunned = false
        for ((seat, choice) in chosen) {
            if (choice != Choice.BREAK || stunned) continue
            val amount = random.between(16, 22) * (if (hardened) 2 else 1)
            enemy = enemy.copy(stance = maxOf(0, enemy.stance - amount))
            events += FightEvent.StanceHit(seat, amount)
            if (enemy.stance == 0) {
                stunned = true
                enemy = enemy.copy(stance = enemy.maxStance, openRounds = 2)
                events += FightEvent.StanceBroken(seat)
            }
        }

        for ((seat, choice) in chosen) {
            if (choice != Choice.ATTACK || enemy.hp == 0) continue
            val critical = random.below(100) < 10
            var damage = fighters[seat].attack * random.between(90, 110) / 100
            damage = damage * 100 / (100 + enemy.defense)
            if (hardened && !stunned) damage /= 2
            if (enemy.openRounds > 0) damage = damage * 3 / 2
            if (critical) damage = damage * 3 / 2
            enemy = enemy.copy(hp = maxOf(0, enemy.hp - damage))
            events += FightEvent.Hit(seat, damage, critical)
        }

        if (enemy.hp > 0) {
            if (stunned) {
                events += FightEvent.EnemyStunned
            } else {
                enemy = enemyActs(state.intent, chosen, fighters, enemy, random, events)
            }
        }
        enemy = enemy.copy(openRounds = maxOf(0, enemy.openRounds - 1))

        val outcome = when {
            enemy.hp == 0 -> Outcome.WON
            fighters.none { it.standing } -> Outcome.LOST
            state.round >= LAST_ROUND -> Outcome.ENEMY_LEFT
            else -> Outcome.ONGOING
        }
        val next = if (outcome == Outcome.ONGOING) {
            state.copy(
                round = state.round + 1,
                intent = nextIntent(state.round + 1, random, fighters),
                enemy = enemy,
                fighters = fighters,
                randomState = random.state,
            )
        } else {
            events += FightEvent.Ended(outcome)
            state.copy(enemy = enemy, fighters = fighters, randomState = random.state, outcome = outcome)
        }
        return RoundResult(state.round, next, events)
    }

    private fun enemyActs(
        intent: Intent,
        chosen: Map<Int, Choice>,
        fighters: MutableList<Fighter>,
        enemy: Enemy,
        random: SeededRandom,
        events: MutableList<FightEvent>,
    ): Enemy {
        var after = enemy
        fun raw(percent: Int, seat: Int): Int =
            enemy.attack * percent / 100 * random.between(90, 110) / 100 * 100 / (100 + fighters[seat].defense)

        fun wound(seat: Int, damage: Int) {
            val f = fighters[seat]
            fighters[seat] = f.copy(hp = maxOf(0, f.hp - damage))
        }

        fun fellCheck(seat: Int) {
            if (!fighters[seat].standing) events += FightEvent.Fell(seat)
        }

        when (intent) {
            Intent.Harden -> events += FightEvent.EnemyHardened
            is Intent.Strike, Intent.Sweep -> {
                val targets = if (intent is Intent.Strike) listOf(intent.seat) else chosen.keys.toList()
                for (seat in targets) {
                    if (!fighters[seat].standing) continue
                    val guarded = chosen[seat] == Choice.GUARD
                    var damage = raw(if (intent is Intent.Strike) 130 else 85, seat)
                    if (guarded) damage /= 2
                    wound(seat, damage)
                    events += FightEvent.Struck(seat, damage, guarded)
                    fellCheck(seat)
                }
            }
            is Intent.Heavy -> for ((seat, choice) in chosen) {
                val full = raw(230, seat)
                val braced = choice.braces
                when {
                    braced == intent.direction -> {
                        val damage = full / 5
                        wound(seat, damage)
                        after = after.copy(stance = maxOf(1, after.stance - 12))
                        events += FightEvent.BracedRight(seat, damage)
                    }
                    braced != null -> {
                        wound(seat, full)
                        events += FightEvent.BracedWrong(seat, full, intent.direction)
                    }
                    else -> {
                        val guarded = choice == Choice.GUARD
                        val damage = if (guarded) full * 6 / 10 else full
                        wound(seat, damage)
                        events += FightEvent.Struck(seat, damage, guarded)
                    }
                }
                fellCheck(seat)
            }
        }
        return after
    }

    private fun nextIntent(round: Int, random: SeededRandom, fighters: List<Fighter>): Intent {
        val standing = fighters.filter { it.standing }.map { it.seat }
        val target = standing[random.below(standing.size)]
        val roll = random.below(100)
        val direction = Direction.entries[random.below(3)]
        return when {
            round % 3 == 0 -> Intent.Heavy(direction, wordSeat = standing[(round / 3) % standing.size])
            round == 1 || roll < 45 -> Intent.Strike(target)
            roll < 75 -> Intent.Sweep
            else -> Intent.Harden
        }
    }
}
