package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/**
 * Raise this whenever the same seed and choices would give a different fight. A new enemy needs no new version:
 * games that do not know it are never invited to it.
 */
const val RULES_VERSION = 5

const val MAX_PARTICIPANTS = 4

enum class Direction { LEFT, RIGHT, ABOVE }

enum class Choice {
    ATTACK,
    BREAK,
    GUARD,
    POTION,
    BRACE_LEFT,
    BRACE_RIGHT,
    BRACE_ABOVE,

    /*
     * Four ways to use Japanese in a fight. Each of them costs focus and asks a question on the device of the
     * player. Whoever is wrong makes a plain attack or guard instead, so a fight never depends on the answer.
     */
    WORD, SHIELD, COUNTER, SPELL;

    val cost: Int get() = when (this) { WORD, SHIELD, COUNTER -> 2; SPELL -> 4; else -> 0 }

    /** What a wrong answer turns it into. */
    val plain: Choice get() = when (this) { WORD, SPELL -> ATTACK; SHIELD, COUNTER -> GUARD; else -> this }

    /** How the server knows it. The numbers were free, so nothing had to change there. */
    val wire: String get() = if (this < WORD) name else "${ordinal - WORD.ordinal}"

    val braces: Direction?
        get() = when (this) {
            BRACE_LEFT -> Direction.LEFT
            BRACE_RIGHT -> Direction.RIGHT
            BRACE_ABOVE -> Direction.ABOVE
            else -> null
        }

    companion object {
        val JAPANESE = listOf(WORD, SHIELD, COUNTER, SPELL)
        fun of(wire: String): Choice = wire.toIntOrNull()?.let { JAPANESE[it] } ?: valueOf(wire)
    }
}

/** What the enemy is about to do. It is decided before the players choose. */
sealed interface Intent {
    /** One blow for one fighter. If it is [written], a sign burns on it, and whoever can read it takes half of what a guard lets through. */
    data class Strike(val seat: Int, val written: Boolean = false) : Intent
    data object Sweep : Intent
    data object Harden : Intent

    /** A sign burns in the air. Whoever reads it is protected, and every device asks at the level of its player. */
    data object Seal : Intent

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
    val traits: Set<Trait> = emptySet(),
    /** Which of the four Japanese skills this fighter has learned. */
    val skills: Set<Choice> = emptySet(),
    /** Focus at the beginning, before traits. */
    val focus: Int = 1,
    /** This fighter can read some kanji, so some blows carry a sign. */
    val signs: Boolean = false,
) {
    /** What a skill costs this fighter. */
    fun cost(choice: Choice): Int = if (choice == Choice.SPELL && Trait.BREATH in traits) choice.cost - 1 else choice.cost

    val safe: Loadout
        get() = copy(
            health = health.coerceIn(1, 999), attack = attack.coerceIn(1, 999), defense = defense.coerceIn(0, 999), critical = critical.coerceIn(0, 75),
            breaking = breaking.coerceIn(10, 400), healing = healing.coerceIn(1, 999), potions = potions.coerceIn(0, 5), taken = taken.coerceIn(50, 200), focus = focus.coerceIn(0, 4),
        )
}

data class Fighter(
    val seat: Int,
    val hp: Int,
    val potions: Int,
    val loadout: Loadout = Loadout(),
    /** Something holds the arms: attacks do a third until a break or a guard tears them free. */
    val tied: Boolean = false,
    /** Grows by one each round. The Japanese skills use it up. */
    val focus: Int = 0,
    /** Has hit something in this fight, and has been saved by a second wind. */
    val opened: Boolean = false,
    val spared: Boolean = false,
    /** Has just turned a blow aside, see [Trait.TURN]. */
    val poised: Boolean = false,
) {
    val maxHp: Int get() = loadout.health
    val standing: Boolean get() = hp > 0
    fun has(trait: Trait) = trait in loadout.traits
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
    /** It has no body in this round, so no hit reaches it. */
    val faded: Boolean get() = breed.fades && round % 2 == 0
    /** Its roof is open, so only a spoken spell gets through unharmed. */
    val unfolded: Boolean get() = breed.folds && round % 2 == 1
    val raging: Boolean get() = breed.rages && enemy.hp * 2 <= enemy.maxHp
    val over: Boolean get() = outcome != Outcome.ONGOING

    /** Whether this fighter sees a sign that can be read instead of guarding. It needs no training and no focus. */
    fun sign(seat: Int): Boolean = when (val i = intent) { Intent.Seal -> true; is Intent.Strike -> i.written && i.seat == seat; else -> false }

    /** Seats that still have to choose. A fallen fighter never holds up the round. */
    val activeSeats: List<Int> get() = fighters.filter { it.standing }.map { it.seat }

    /** Short fingerprint of everything that matters. Phones compare it after each round. */
    fun checksum(version: Int = RULES_VERSION): String {
        val text = buildString {
            append(version).append('|').append(seed).append('|').append(round).append('|')
            append(randomState).append('|').append(outcome.name).append('|')
            append(enemy.hp).append(',').append(enemy.stance).append(',').append(enemy.openRounds).append('|')
            fighters.forEach { append(it.seat).append(':').append(it.hp).append(':').append(it.potions).append(if (it.tied) "t" else "")
                if (it.loadout.skills.isNotEmpty() || it.loadout.traits.isNotEmpty()) append(it.focus).append(if (it.opened) "o" else "").append(if (it.spared) "s" else "").append(if (it.poised) "p" else "")
                append(';')
            }
            append('|')
            when (val i = intent) {
                is Intent.Strike -> append("S").append(i.seat).append(if (i.written) "w" else "")
                Intent.Sweep -> append("W")
                Intent.Harden -> append("H")
                Intent.Seal -> append("C")
                is Intent.Heavy -> append("V").append(i.direction.name).append(i.wordSeat).append(i.not?.name.orEmpty()).append(if (i.notFirst) "f" else "")
            }
            if (breed != Breed.BOAR) append('|').append(breed.id).append(if (breed.phase > 1) "${breed.phase}" else "").append(if (breed.chips > 0) enemy.defense else "")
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
    data class Hit(val seat: Int, val damage: Int, val critical: Boolean, /** The skill behind it. */ val by: Choice = Choice.ATTACK) : FightEvent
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

    /** A hit went through it, because it had no body. */
    data class Missed(val seat: Int) : FightEvent
    data class Scattered(val seat: Int) : FightEvent
    /** The enemy drank from the wound. */
    data class Fed(val amount: Int) : FightEvent
    /** A plate broke off. [defense] is what is left. */
    data class Chipped(val seat: Int, val defense: Int) : FightEvent
    /** A shield of words took the whole blow. */
    data class Shielded(val seat: Int) : FightEvent
    /** The burning sign was read in time. */
    data class Read(val seat: Int, val damage: Int) : FightEvent
    data class Spared(val seat: Int) : FightEvent
    /** It had to bow back, and lost its balance. */
    data class Bowed(val seat: Int) : FightEvent
    /** It was charged when somebody touched it. */
    data class Shocked(val seat: Int, val damage: Int) : FightEvent
    /** The water on its head filled up again. */
    data class Mended(val amount: Int) : FightEvent
    /** The enemy fights by a new rule from now on. */
    data class Changed(val phase: Int) : FightEvent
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
    /** Percent of the damage of a strike that heals it. A guard gives it nothing. */
    val feeds: Int = 0,
    /** A guard against a strike scatters it, and the next hits land harder. */
    val scatters: Boolean = false,
    /** Every blow against its stance breaks off this much defense, for good. */
    val chips: Int = 0,
    /** Every second round it has no body, and hits go through it. */
    val fades: Boolean = false,
    /** Whoever guards while it makes itself small has bowed to it. It bows back, and that breaks its stance. */
    val bows: Boolean = false,
    /** While it makes itself small it heals so many percent of its health, unless something stops it. */
    val mends: Int = 0,
    /** Every odd round it is open like a roof. Hardly anything gets through then, but a push turns it inside out. */
    val folds: Boolean = false,
    /** A heavy blow that meets the right brace throws it off balance, and the next hits land harder. */
    val stumbles: Boolean = false,
    /** Whoever hits it while it makes itself small gets a shock, with so many percent of its strength. */
    val shocks: Int = 0,
    /** What it does, one letter for each round and then again: S strike, W sweep, D harden, H heavy, C a burning sign. */
    val pattern: String = "",
    val rounds: Int = Fight.LAST_ROUND,
    /** What it turns into below [at] percent of its health. [fury] is its strength from then on, in percent of before. */
    val next: Breed? = null,
    val at: Int = 0,
    val fury: Int = 100,
    val phase: Int = 1,
) {
    companion object {
        val BOAR = Breed("boar")
        val WOLF = Breed("wolf", health = 150, attack = 150, stance = 100, heavyEvery = 4, strikes = 72, sweeps = 18, bites = 2, trips = 110)
        val SPIDER = Breed("spider", health = 135, attack = 96, stance = 80, heavyEvery = 4, strikes = 74, sweeps = 12, ties = true)
        val SLIME = Breed("slime", health = 135, attack = 105, stance = 60, defense = 0, heavyEvery = 4, strikes = 30, sweeps = 70, soft = 45)
        val SALAMANDER = Breed("salamander", health = 150, attack = 100, stance = 120, defense = 20, strikes = 42, sweeps = 34, rages = true, denies = true, rounds = 14)

        val BATS = Breed("bats", health = 115, attack = 112, stance = 70, defense = 5, heavyEvery = 5, strikes = 60, sweeps = 30, feeds = 130, scatters = true, rounds = 12)
        val CRAB = Breed("crab", health = 112, attack = 112, stance = 170, defense = 180, heavyEvery = 4, strikes = 45, sweeps = 45, chips = 60, rounds = 12)
        val WISP = Breed("wisp", health = 128, attack = 128, stance = 70, defense = 10, heavyEvery = 5, strikes = 55, sweeps = 45, fades = true, rounds = 12)

        /** From here on enemies expect gear from the forge. */
        val KAPPA = Breed("kappa", health = 265, attack = 170, stance = 170, defense = 40, pattern = "SDWSDH", bows = true, mends = 12, rounds = 16)
        val UMBRELLA = Breed("umbrella", health = 235, attack = 150, stance = 80, defense = 10, heavyEvery = 4, strikes = 60, sweeps = 34, folds = true, rounds = 16)

        /** The coast, the temple and the wilds expect the best gear that one can make without them. */
        val OCTOPUS = Breed("octopus", health = 345, attack = 205, stance = 130, defense = 20, heavyEvery = 4, strikes = 66, sweeps = 34, bites = 2, ties = true, rounds = 18)
        val LION = Breed("lion", health = 300, attack = 205, stance = 230, defense = 260, pattern = "SDSWH", chips = 45, denies = true, rounds = 20)
        val TENGU = Breed("tengu", health = 380, attack = 215, stance = 120, defense = 30, heavyEvery = 2, strikes = 60, sweeps = 40, stumbles = true, denies = true, rounds = 20)
        val ONI = Breed("oni", health = 450, attack = 245, stance = 200, defense = 50, strikes = 45, sweeps = 40, trips = 130, rages = true, rounds = 24)

        val EEL = Breed("eel", health = 200, attack = 180, stance = 90, defense = 10, pattern = "SDWS", shocks = 120, rounds = 14)
        val MASK = Breed("mask", health = 210, attack = 172, stance = 90, defense = 10, pattern = "SCWSC", fades = true, rounds = 14)
        val SOLDIER = Breed("soldier", health = 195, attack = 185, stance = 170, defense = 150, pattern = "SDWH", bows = true, chips = 40, rounds = 14)

        /** The regent of the sunken city: first by the rules, then in the dark, then for herself. */
        val REGENT = Breed(
            "regent", health = 540, attack = 152, stance = 180, defense = 50, pattern = "SWHC", rounds = 34, phase = 1,
            next = Breed(
                "regent", health = 540, attack = 152, stance = 180, defense = 40, pattern = "SCWH", fades = true, rounds = 34, at = 66, phase = 2,
                next = Breed("regent", health = 540, attack = 152, stance = 180, defense = 10, pattern = "SWSCH", feeds = 90, rounds = 34, at = 33, fury = 115, phase = 3),
            ),
        )

        /** The old fire: it calls, it glows, it burns. */
        val DRAGON = Breed(
            "dragon", health = 720, attack = 176, stance = 200, defense = 90, pattern = "SHWH", denies = true, rounds = 40, phase = 1,
            next = Breed(
                "dragon", health = 720, attack = 176, stance = 200, defense = 70, pattern = "SDWC", shocks = 90, mends = 3, rounds = 40, at = 66, phase = 2,
                next = Breed("dragon", health = 720, attack = 176, stance = 200, defense = 20, pattern = "HSCW", denies = true, rounds = 40, at = 30, fury = 115, phase = 3),
            ),
        )

        /** The clay guardian: first it repeats itself, then it writes, then it breaks. */
        val GUARDIAN = Breed(
            "guardian", health = 330, attack = 104, stance = 130, defense = 40, pattern = "SWH", rounds = 22, phase = 1,
            next = Breed(
                "guardian", health = 330, attack = 104, stance = 130, defense = 30, pattern = "CSWH", rounds = 22, at = 66, phase = 2,
                next = Breed("guardian", health = 330, attack = 104, stance = 130, defense = 0, pattern = "HSCW", rounds = 22, at = 33, fury = 125, phase = 3),
            ),
        )

        val all: Map<String, Breed> = listOf(BOAR, WOLF, SPIDER, SLIME, SALAMANDER, BATS, CRAB, WISP, KAPPA, UMBRELLA, GUARDIAN, OCTOPUS, LION, TENGU, ONI, EEL, MASK, SOLDIER, REGENT, DRAGON).associateBy { it.id }
        fun of(id: String): Breed = all.getValue(id)
    }
}

object Fight {
    const val LAST_ROUND = 10

    /** Extra defense of an open umbrella. */
    private const val ROOF = 220

    /** Enemy strength by group size, set by simulating thousands of fights (see FightTest). */
    private val ENEMY_HP = listOf(58, 126, 195, 265)
    private val ENEMY_ATTACK = listOf(17, 20, 22, 24)

    /** A fight between equal standard fighters. */
    fun start(seed: Long, participants: Int): FightState = start(seed, List(participants) { Loadout() })

    /** Most focus that somebody can hold. */
    const val FOCUS = 5

    /** One blow in so many carries a sign, for those who can read. */
    const val WRITTEN = 4

    /** The seat of a fighter is the position in [party]. [shape] is the health and the remedies that are left, if this is not the first fight of the day. */
    fun start(seed: Long, party: List<Loadout>, breed: Breed = Breed.BOAR, shape: List<Pair<Int, Int>>? = null): FightState {
        val participants = party.size
        require(participants in 1..MAX_PARTICIPANTS) { "1 to $MAX_PARTICIPANTS participants" }
        val random = SeededRandom(seed)
        val hp = ENEMY_HP[participants - 1] * breed.health / 100
        val stance = (40 + 20 * (participants - 1)) * breed.stance / 100
        val fighters = party.mapIndexed { seat, l ->
            l.safe.let { Fighter(seat, hp = shape?.get(seat)?.first?.coerceIn(1, it.health) ?: it.health, potions = shape?.get(seat)?.second ?: it.potions, loadout = it, focus = minOf(FOCUS, it.focus + if (Trait.CLEAR in it.traits) 2 else 0)) }
        }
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
        fun able(c: Choice) = c in fighter.loadout.skills && fighter.focus >= fighter.loadout.cost(c)
        return if (state.intent is Intent.Heavy) {
            listOf(Choice.BRACE_LEFT, Choice.BRACE_ABOVE, Choice.BRACE_RIGHT, Choice.BREAK, Choice.GUARD)
        } else {
            buildList {
                add(Choice.ATTACK)
                add(Choice.BREAK)
                add(Choice.GUARD)
                if (fighter.potions > 0 && fighter.hp < fighter.maxHp) add(Choice.POTION)
                val aimed = state.intent == Intent.Sweep || (state.intent as? Intent.Strike)?.seat == seat
                if (able(Choice.WORD)) add(Choice.WORD)
                if (state.sign(seat) || aimed && able(Choice.SHIELD)) add(Choice.SHIELD)
                if (aimed && able(Choice.COUNTER)) add(Choice.COUNTER)
                if (able(Choice.SPELL)) add(Choice.SPELL)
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
            val f = fighters[seat]
            val cost = if (choice == Choice.SHIELD && state.sign(seat)) 0 else f.loadout.cost(choice)
            fighters[seat] = f.copy(focus = minOf(FOCUS, f.focus - cost + 1))
        }

        for ((seat, choice) in chosen) {
            if (choice != Choice.POTION) continue
            val f = fighters[seat]
            val healed = minOf(f.loadout.healing, f.maxHp - f.hp)
            val belt = f.has(Trait.BITTER)
            fighters[seat] = f.copy(hp = f.hp + healed, potions = f.potions - 1, tied = f.tied && !belt, focus = minOf(FOCUS, f.focus + if (belt) 1 else 0))
            events += FightEvent.Healed(seat, healed)
        }

        var stunned = false
        for ((seat, choice) in chosen) {
            if (choice != Choice.BREAK || stunned) continue
            val amount = random.between(16, 22) * (if (hardened || fighters[seat].tied || state.unfolded) 2 else 1) * fighters[seat].loadout.breaking / 100
            enemy = enemy.copy(stance = maxOf(0, enemy.stance - amount))
            events += FightEvent.StanceHit(seat, amount)
            if (state.breed.chips > 0 && enemy.defense > 0) {
                enemy = enemy.copy(defense = maxOf(0, enemy.defense - state.breed.chips))
                events += FightEvent.Chipped(seat, enemy.defense)
            }
            if (enemy.stance == 0) {
                stunned = true
                enemy = enemy.copy(stance = enemy.maxStance, openRounds = 2)
                events += FightEvent.StanceBroken(seat)
            }
        }

        if (state.breed.bows && hardened && !stunned) chosen.entries.firstOrNull { it.value == Choice.GUARD }?.let { (seat, _) ->
            stunned = true
            enemy = enemy.copy(stance = enemy.maxStance, openRounds = 2)
            events += FightEvent.Bowed(seat)
        }

        for ((seat, choice) in chosen) {
            if ((choice != Choice.ATTACK && choice != Choice.WORD && choice != Choice.SPELL) || enemy.hp == 0) continue
            val f = fighters[seat]
            val critical = random.below(100) < f.loadout.critical || !f.opened && f.has(Trait.FIRST)
            fighters[seat] = f.copy(opened = true, poised = false)
            var damage = f.loadout.attack * random.between(90, 110) / 100
            if (f.has(Trait.RECKLESS)) damage = damage * 125 / 100
            if (choice == Choice.SPELL) {
                // A whole sentence reaches everything: no armour, no hardened skin, no missing body.
                damage *= 2
            } else {
                if (state.faded) {
                    events += FightEvent.Missed(seat)
                    continue
                }
                val sharp = f.has(Trait.PIERCE)
                damage = damage * 100 / (100 + (if (sharp) 0 else enemy.defense) + if (state.unfolded) ROOF else 0)
                if (hardened && !stunned && !sharp) damage /= 2
                if (enemy.openRounds == 0) damage = damage * state.breed.soft / 100
                if (f.tied) damage /= 3
                if (choice == Choice.WORD) damage = damage * 14 / 10
            }
            if (enemy.openRounds > 0) damage = damage * 3 / 2
            if (critical) damage = damage * 3 / 2
            if (f.poised) damage = damage * 3 / 2
            enemy = enemy.copy(hp = maxOf(0, enemy.hp - damage), stance = if (f.has(Trait.SHAKER)) maxOf(1, enemy.stance - 6) else enemy.stance)
            events += FightEvent.Hit(seat, damage, critical, choice)
            if (f.has(Trait.ECHO) && state.round % 3 == 0 && enemy.hp > 0) {
                enemy = enemy.copy(hp = maxOf(0, enemy.hp - damage))
                events += FightEvent.Hit(seat, damage, critical, choice)
            }
        }

        // It hums before it shocks, so nobody has to touch it. Words keep their distance only as a whole sentence.
        if (state.breed.shocks > 0 && hardened && !stunned && enemy.hp > 0) for ((seat, choice) in chosen) {
            if (choice != Choice.ATTACK && choice != Choice.WORD) continue
            val f = fighters[seat]
            val damage = minOf(f.hp - 1, enemy.attack * state.breed.shocks / 100 * 100 / (100 + f.loadout.defense) * f.loadout.taken / 100)
            if (damage <= 0) continue
            fighters[seat] = f.copy(hp = f.hp - damage)
            events += FightEvent.Shocked(seat, damage)
        }

        // Tearing free takes a guard or a break, an attack or a potion does not do it.
        for ((seat, choice) in chosen) if (fighters[seat].tied && choice != Choice.ATTACK && choice != Choice.WORD && choice != Choice.POTION) fighters[seat] = fighters[seat].copy(tied = false)

        if (enemy.hp > 0) {
            if (stunned) {
                events += FightEvent.EnemyStunned
            } else {
                enemy = enemyActs(state.breed, state.intent, chosen, fighters, enemy, random, events)
            }
        }
        enemy = enemy.copy(openRounds = maxOf(0, enemy.openRounds - 1))
        for ((seat, choice) in chosen) {
            val turned = choice == Choice.GUARD || choice.braces != null && choice.braces == (state.intent as? Intent.Heavy)?.direction
            if (turned && fighters[seat].has(Trait.TURN)) fighters[seat] = fighters[seat].copy(poised = true)
        }

        var breed = state.breed
        breed.next?.takeIf { enemy.hp in 1..enemy.maxHp * it.at / 100 }?.let { n ->
            breed = n
            enemy = enemy.copy(attack = enemy.attack * n.fury / 100, defense = n.defense, stance = enemy.maxStance)
            events += FightEvent.Changed(n.phase)
        }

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
                intent = nextIntent(state.round + 1, random, fighters, breed, raging),
                breed = breed,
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
        fun raw(percent: Int, seat: Int): Int = fighters[seat].let { f ->
            val taken = f.loadout.taken * if (f.has(Trait.RECKLESS)) 110 else 100
            enemy.attack * percent / 100 * random.between(90, 110) / 100 * 100 / (100 + f.loadout.defense) * taken / 10000
        }

        fun wound(seat: Int, damage: Int) {
            val f = fighters[seat]
            if (damage >= f.hp && f.hp > 1 && !f.spared && f.has(Trait.SECOND)) {
                fighters[seat] = f.copy(hp = 1, spared = true)
                events += FightEvent.Spared(seat)
            } else fighters[seat] = f.copy(hp = maxOf(0, f.hp - damage))
        }

        /** Something comes back at the enemy. Only a real counterattack can end the fight. */
        fun back(seat: Int, percent: Int, stance: Int, by: Choice?) {
            val damage = minOf(fighters[seat].loadout.attack * percent / 100 * 100 / (100 + after.defense), if (by == null) after.hp - 1 else after.hp)
            after = after.copy(hp = after.hp - damage, stance = maxOf(1, after.stance - stance))
            if (damage > 0) events += if (by == null) FightEvent.Tripped(seat, damage) else FightEvent.Hit(seat, damage, false, by)
        }

        fun fellCheck(seat: Int) {
            if (!fighters[seat].standing) events += FightEvent.Fell(seat)
        }

        when (intent) {
            Intent.Harden -> {
                events += FightEvent.EnemyHardened
                val healed = minOf(after.maxHp * breed.mends / 100, after.maxHp - after.hp)
                if (healed > 0) {
                    after = after.copy(hp = after.hp + healed)
                    events += FightEvent.Mended(healed)
                }
            }
            Intent.Seal -> for ((seat, choice) in chosen) {
                val full = raw(190, seat)
                val damage = when (choice) { Choice.SHIELD -> full / 5; Choice.GUARD -> full * 6 / 10; else -> full }
                if (choice == Choice.SHIELD) {
                    after = after.copy(stance = maxOf(1, after.stance - 14))
                    events += FightEvent.Read(seat, damage)
                } else events += FightEvent.Struck(seat, damage, choice == Choice.GUARD)
                wound(seat, damage)
                fellCheck(seat)
            }
            is Intent.Strike, Intent.Sweep -> {
                val targets = if (intent is Intent.Strike) listOf(intent.seat) else chosen.keys.toList()
                for (seat in targets) {
                    if (!fighters[seat].standing) continue
                    val choice = chosen[seat]
                    val guarded = choice == Choice.GUARD || choice == Choice.COUNTER
                    val strike = intent is Intent.Strike
                    if (intent is Intent.Strike && intent.written && choice == Choice.SHIELD) {
                        // All bites at once: the sign holds the whole blow together.
                        val damage = raw(130, seat) / 4
                        after = after.copy(stance = maxOf(1, after.stance - 6))
                        events += FightEvent.Read(seat, damage)
                        wound(seat, damage)
                        fellCheck(seat)
                        continue
                    }
                    if (choice == Choice.SHIELD) {
                        events += FightEvent.Shielded(seat)
                        continue
                    }
                    repeat(if (strike) breed.bites else 1) {
                        if (!fighters[seat].standing) return@repeat
                        var damage = raw(if (strike) 130 / breed.bites else 85, seat)
                        if (guarded) damage /= 2
                        events += FightEvent.Struck(seat, damage, guarded)
                        wound(seat, damage)
                        fellCheck(seat)
                        val fed = if (guarded || !strike || after.openRounds > 0) 0 else minOf(damage * breed.feeds / 100, after.maxHp - after.hp)
                        if (fed > 0) {
                            after = after.copy(hp = after.hp + fed)
                            events += FightEvent.Fed(fed)
                        }
                    }
                    if (fighters[seat].standing) {
                        if (strike && guarded && breed.scatters) {
                            after = after.copy(openRounds = 2)
                            events += FightEvent.Scattered(seat)
                        }
                        if (choice == Choice.COUNTER) back(seat, 120, 8, Choice.COUNTER)
                        if (strike && guarded && breed.trips > 0) back(seat, breed.trips, 12, null)
                        if (strike && choice == Choice.GUARD && fighters[seat].has(Trait.THORNS)) back(seat, 50, 0, null)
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
                        after = after.copy(stance = maxOf(1, after.stance - 12), openRounds = if (breed.stumbles) 2 else after.openRounds)
                        events += FightEvent.BracedRight(seat, damage)
                        if (breed.stumbles) events += FightEvent.Scattered(seat)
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
        val fixed = breed.pattern.takeIf { it.isNotEmpty() }?.let { it[(round - 1) % it.length] }
        // Only drawn for somebody who can read it, so fights without signs stay as they were.
        fun strike() = Intent.Strike(target, written = fighters[target].loadout.signs && random.below(WRITTEN) == 0)
        return when {
            fixed == 'S' -> strike()
            fixed == 'W' -> Intent.Sweep
            fixed == 'D' -> Intent.Harden
            fixed == 'C' -> Intent.Seal
            fixed == 'H' || round % every == 0 -> Intent.Heavy(direction, wordSeat = standing[(if (fixed == null) round / every else round / breed.pattern.length) % standing.size]).let { heavy ->
                if (!breed.denies) heavy
                else heavy.copy(not = Direction.entries.filter { it != direction }[random.below(2)], notFirst = random.below(2) == 0)
            }
            round == 1 || roll < breed.strikes -> strike()
            roll < breed.strikes + breed.sweeps -> Intent.Sweep
            else -> Intent.Harden
        }
    }
}
