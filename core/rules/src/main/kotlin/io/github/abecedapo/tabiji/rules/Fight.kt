package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/**
 * Raise this whenever the same seed and choices would give a different fight. A new enemy needs no new version:
 * games that do not know it are never invited to it.
 */
const val RULES_VERSION = 2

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

    /**
     * The heavy blow. [wordSeat] is the only phone that shows the direction, and in Japanese.
     * Some calls also say where it does not come from: [not], and [notFirst] if that is said first.
     */
    data class Heavy(val direction: Direction, val wordSeat: Int, val not: Direction? = null, val notFirst: Boolean = false) : Intent
}

enum class Outcome { ONGOING, WON, LOST, ENEMY_LEFT }

/**
 * What a character brings into a fight. The defaults are the standard fighter of a practice fight.
 * Everything is a whole number, and [safe] keeps a damaged save from breaking the rules.
 */
@Serializable
data class Loadout(
    val health: Int = 60,
    val attack: Int = 20,
    val defense: Int = 20,
    /** Chance of a critical hit in percent. */
    val critical: Int = 10,
    /** Strength of breaking the stance in percent. */
    val breaking: Int = 100,
    /** How much health one potion restores. */
    val healing: Int = 28,
    val potions: Int = 2,
    /** Damage taken in percent. This is where the chosen difficulty works, for each player alone. */
    val taken: Int = 100,
) {
    val safe: Loadout
        get() = Loadout(
            health.coerceIn(1, 999), attack.coerceIn(1, 999), defense.coerceIn(0, 999), critical.coerceIn(0, 75),
            breaking.coerceIn(10, 400), healing.coerceIn(1, 999), potions.coerceIn(0, 5), taken.coerceIn(50, 200),
        )
}

data class Fighter(
    val seat: Int,
    val hp: Int,
    val potions: Int,
    val loadout: Loadout = Loadout(),
    /** Something holds the arms: attacks do a third until a break or a guard tears them free. */
    val tied: Boolean = false,
) {
    val maxHp: Int get() = loadout.health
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
    val breed: Breed = Breed.BOAR,
) {
    val raging: Boolean get() = breed.rages && enemy.hp * 2 <= enemy.maxHp
    val over: Boolean get() = outcome != Outcome.ONGOING

    /** Seats that still have to choose. A fallen fighter never holds up the round. */
    val activeSeats: List<Int> get() = fighters.filter { it.standing }.map { it.seat }

    /** Short fingerprint of everything that matters. Phones compare it after each round. */
    fun checksum(): String {
        val text = buildString {
            append(RULES_VERSION).append('|').append(seed).append('|').append(round).append('|')
            append(randomState).append('|').append(outcome.name).append('|')
            append(enemy.hp).append(',').append(enemy.stance).append(',').append(enemy.openRounds).append('|')
            fighters.forEach { append(it.seat).append(':').append(it.hp).append(':').append(it.potions).append(if (it.tied) "t;" else ";") }
            append('|')
            when (val i = intent) {
                is Intent.Strike -> append("S").append(i.seat)
                Intent.Sweep -> append("W")
                Intent.Harden -> append("H")
                is Intent.Heavy -> append("V").append(i.direction.name).append(i.wordSeat).append(i.not?.name.orEmpty()).append(if (i.notFirst) "f" else "")
            }
            if (breed != Breed.BOAR) append('|').append(breed.id)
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
    /** The strike ran into a guard, which hits back. */
    data class Tripped(val seat: Int, val damage: Int) : FightEvent
    data class Tied(val seat: Int) : FightEvent
    data object Enraged : FightEvent
    data class Fell(val seat: Int) : FightEvent
    data class Ended(val outcome: Outcome) : FightEvent
}

data class RoundResult(val round: Int, val state: FightState, val events: List<FightEvent>)

/**
 * How one kind of enemy fights. The boar is the measure: health, attack and stance are percent of it.
 * Two devices need the same numbers, so they live here and not in the texts of the world.
 */
data class Breed(
    val id: String,
    val health: Int = 100,
    val attack: Int = 100,
    val stance: Int = 100,
    val defense: Int = 15,
    /** A heavy blow comes every so many rounds. */
    val heavyEvery: Int = 3,
    /** Chance in percent of a strike and of a sweep. What is left is the chance to harden. */
    val strikes: Int = 45,
    val sweeps: Int = 30,
    /** One strike is this many bites. */
    val bites: Int = 1,
    /** Whoever guards against a strike hits back, with so many percent of an attack, and shakes its stance. */
    val trips: Int = 0,
    /** A strike that meets no guard ties the arms. Attacks hardly work then, but breaking pulls at the threads and counts double. */
    val ties: Boolean = false,
    /** Damage in percent that gets through while its stance holds. */
    val soft: Int = 100,
    /** Below half health, heavy blows come every second round. */
    val rages: Boolean = false,
    /** Its calls also say where the blow does not come from. */
    val denies: Boolean = false,
    val rounds: Int = Fight.LAST_ROUND,
) {
    companion object {
        val BOAR = Breed("boar")
        val WOLF = Breed("wolf", health = 150, attack = 150, stance = 100, heavyEvery = 4, strikes = 72, sweeps = 18, bites = 2, trips = 110)
        val SPIDER = Breed("spider", health = 135, attack = 96, stance = 80, heavyEvery = 4, strikes = 74, sweeps = 12, ties = true)
        val SLIME = Breed("slime", health = 135, attack = 105, stance = 60, defense = 0, heavyEvery = 4, strikes = 30, sweeps = 70, soft = 45)
        val SALAMANDER = Breed("salamander", health = 150, attack = 100, stance = 120, defense = 20, strikes = 42, sweeps = 34, rages = true, denies = true, rounds = 14)

        val all: Map<String, Breed> = listOf(BOAR, WOLF, SPIDER, SLIME, SALAMANDER).associateBy { it.id }
        fun of(id: String): Breed = all.getValue(id)
    }
}

object Fight {
    const val LAST_ROUND = 10

    /** Enemy strength by group size, set by simulating thousands of fights (see FightTest). */
    private val ENEMY_HP = listOf(58, 126, 195, 265)
    private val ENEMY_ATTACK = listOf(17, 20, 22, 24)

    /** A fight between equal standard fighters. */
    fun start(seed: Long, participants: Int): FightState = start(seed, List(participants) { Loadout() })

    /** The seat of a fighter is the position in [party]. */
    fun start(seed: Long, party: List<Loadout>, breed: Breed = Breed.BOAR): FightState {
        val participants = party.size
        require(participants in 1..MAX_PARTICIPANTS) { "1 to $MAX_PARTICIPANTS participants" }
        val random = SeededRandom(seed)
        val hp = ENEMY_HP[participants - 1] * breed.health / 100
        val stance = (40 + 20 * (participants - 1)) * breed.stance / 100
        val fighters = party.mapIndexed { seat, l -> l.safe.let { Fighter(seat, hp = it.health, potions = it.potions, loadout = it) } }
        val intent = nextIntent(round = 1, random, fighters, breed, raging = false)
        return FightState(
            seed = seed,
            round = 1,
            randomState = random.state,
            enemy = Enemy(hp, maxHp = hp, stance, maxStance = stance, attack = ENEMY_ATTACK[participants - 1] * breed.attack / 100, defense = breed.defense),
            fighters = fighters,
            intent = intent,
            outcome = Outcome.ONGOING,
            breed = breed,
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
            val healed = minOf(f.loadout.healing, f.maxHp - f.hp)
            fighters[seat] = f.copy(hp = f.hp + healed, potions = f.potions - 1)
            events += FightEvent.Healed(seat, healed)
        }

        var stunned = false
        for ((seat, choice) in chosen) {
            if (choice != Choice.BREAK || stunned) continue
            val amount = random.between(16, 22) * (if (hardened || fighters[seat].tied) 2 else 1) * fighters[seat].loadout.breaking / 100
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
            val critical = random.below(100) < fighters[seat].loadout.critical
            var damage = fighters[seat].loadout.attack * random.between(90, 110) / 100
            damage = damage * 100 / (100 + enemy.defense)
            if (hardened && !stunned) damage /= 2
            if (enemy.openRounds == 0) damage = damage * state.breed.soft / 100
            if (fighters[seat].tied) damage /= 3
            if (enemy.openRounds > 0) damage = damage * 3 / 2
            if (critical) damage = damage * 3 / 2
            enemy = enemy.copy(hp = maxOf(0, enemy.hp - damage))
            events += FightEvent.Hit(seat, damage, critical)
        }

        // Tearing free takes a guard or a break, an attack or a potion does not do it.
        for ((seat, choice) in chosen) if (fighters[seat].tied && choice != Choice.ATTACK && choice != Choice.POTION) fighters[seat] = fighters[seat].copy(tied = false)

        if (enemy.hp > 0) {
            if (stunned) {
                events += FightEvent.EnemyStunned
            } else {
                enemy = enemyActs(state.breed, state.intent, chosen, fighters, enemy, random, events)
            }
        }
        enemy = enemy.copy(openRounds = maxOf(0, enemy.openRounds - 1))

        val outcome = when {
            enemy.hp == 0 -> Outcome.WON
            fighters.none { it.standing } -> Outcome.LOST
            state.round >= state.breed.rounds -> Outcome.ENEMY_LEFT
            else -> Outcome.ONGOING
        }
        val next = if (outcome == Outcome.ONGOING) {
            val raging = state.copy(enemy = enemy).raging
            if (raging && !state.raging) events += FightEvent.Enraged
            state.copy(
                round = state.round + 1,
                intent = nextIntent(state.round + 1, random, fighters, state.breed, raging),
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
        breed: Breed,
        intent: Intent,
        chosen: Map<Int, Choice>,
        fighters: MutableList<Fighter>,
        enemy: Enemy,
        random: SeededRandom,
        events: MutableList<FightEvent>,
    ): Enemy {
        var after = enemy
        fun raw(percent: Int, seat: Int): Int =
            enemy.attack * percent / 100 * random.between(90, 110) / 100 * 100 / (100 + fighters[seat].loadout.defense) * fighters[seat].loadout.taken / 100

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
                    val strike = intent is Intent.Strike
                    repeat(if (strike) breed.bites else 1) {
                        if (!fighters[seat].standing) return@repeat
                        var damage = raw(if (strike) 130 / breed.bites else 85, seat)
                        if (guarded) damage /= 2
                        wound(seat, damage)
                        events += FightEvent.Struck(seat, damage, guarded)
                        fellCheck(seat)
                    }
                    if (strike && guarded && breed.trips > 0 && fighters[seat].standing) {
                        // It neither falls nor breaks by itself, somebody still has to do that.
                        val back = fighters[seat].loadout.attack * breed.trips / 100 * 100 / (100 + after.defense)
                        val damage = minOf(back, after.hp - 1)
                        after = after.copy(hp = after.hp - damage, stance = maxOf(1, after.stance - 12))
                        if (damage > 0) events += FightEvent.Tripped(seat, damage)
                    }
                    if (strike && !guarded && breed.ties && fighters[seat].standing) {
                        fighters[seat] = fighters[seat].copy(tied = true)
                        events += FightEvent.Tied(seat)
                    }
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

    private fun nextIntent(round: Int, random: SeededRandom, fighters: List<Fighter>, breed: Breed, raging: Boolean): Intent {
        val standing = fighters.filter { it.standing }.map { it.seat }
        val target = standing[random.below(standing.size)]
        val roll = random.below(100)
        val direction = Direction.entries[random.below(3)]
        val every = if (raging) 2 else breed.heavyEvery
        return when {
            round % every == 0 -> Intent.Heavy(direction, wordSeat = standing[(round / every) % standing.size]).let { heavy ->
                if (!breed.denies) heavy
                else heavy.copy(not = Direction.entries.filter { it != direction }[random.below(2)], notFirst = random.below(2) == 0)
            }
            round == 1 || roll < breed.strikes -> Intent.Strike(target)
            roll < breed.strikes + breed.sweeps -> Intent.Sweep
            else -> Intent.Harden
        }
    }
}
