package io.github.abecedapo.tabiji.rules

/**
 * Raise this whenever the same seed and answers would give a different fight. A new enemy needs no new version:
 * games that do not know it are never invited to it.
 */
const val RULES_VERSION = 6

const val MAX_PARTICIPANTS = 4

enum class Direction { LEFT, RIGHT, ABOVE }

/**
 * How a question went. A fight is nothing but questions in turns: with the first three one strikes, with the last
 * three one meets a blow. Only the result travels between devices, because everyone is asked at their own level.
 * The [wire] names were free on the server, so nothing had to change there. Whoever stays away for too long gets
 * GUARD from it: no hit, and half a blow.
 */
enum class Deed(val wire: String) {
    /** The answer was right. */
    HIT("ATTACK"),
    MISS("0"),
    /** A remedy instead of an answer. */
    DRINK("POTION"),

    /** In time and right. */
    BLOCK("1"),
    /** Almost. */
    GRAZE("GUARD"),
    OPEN("2");

    val strikes: Boolean get() = this <= DRINK

    companion object {
        fun of(wire: String): Deed? = entries.firstOrNull { it.wire == wire }
    }
}

/** Whose turn it is, and what happens in it. It is decided before anybody is asked. */
sealed interface Intent {
    /** The fighters strike. If the enemy is [small], it has turned to stone or hidden, and hits do half. */
    data class Yours(val small: Boolean = false) : Intent

    /** One blow for one fighter. If it is [written], a sign burns on it. */
    data class Strike(val seat: Int, val written: Boolean = false) : Intent
    data object Sweep : Intent

    /** A sign burns in the air, and every device asks at the level of its player. */
    data object Seal : Intent

    /**
     * The heavy blow. [wordSeat] is the only phone that shows the direction, and in Japanese.
     * Some calls also say where it does not come from: [not], and [notFirst] if that is said first.
     */
    data class Heavy(val direction: Direction, val wordSeat: Int, val not: Direction? = null, val notFirst: Boolean = false) : Intent
}

enum class Outcome { ONGOING, WON, LOST, ENEMY_LEFT }

data class Fighter(
    val seat: Int,
    val hp: Int,
    val potions: Int,
    val loadout: Loadout = Loadout(),
    /** Something holds the arms: hits do a third until a right answer tears them free. */
    val tied: Boolean = false,
    /** Right answers in a row. Each of them makes the next hit a little harder. */
    val streak: Int = 0,
    /** Has hit something in this fight, and has been saved by a second wind. */
    val opened: Boolean = false,
    val spared: Boolean = false,
    /** Has just turned a blow aside, see [Trait.TURN]. */
    val poised: Boolean = false,
) {
    val maxHp: Int get() = loadout.health
    val standing: Boolean get() = hp > 0
    fun has(trait: Trait) = trait in loadout.traits
    val canDrink: Boolean get() = potions > 0 && hp < maxHp && standing

    /** Whether the next right answer is a spell. */
    val spellNext: Boolean get() = loadout.spell > 0 && (streak + 1) % loadout.spell == 0
}

data class Enemy(
    val hp: Int,
    val maxHp: Int,
    val stance: Int,
    val maxStance: Int,
    val attack: Int,
    val defense: Int = 15,
    /** Turns of the fighters in which hits still land harder. */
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
    /** How often it was the enemy's turn, counting the times when it made itself small. */
    val turns: Int = 0,
) {
    /** Whether the fighters strike in this round. */
    val yours: Boolean get() = intent is Intent.Yours

    /** It made itself small and does not strike. */
    val small: Boolean get() = (intent as? Intent.Yours)?.small == true
    val faded: Boolean get() = breed.fades && turns % 2 == 1
    val unfolded: Boolean get() = breed.folds && turns % 2 == 0
    val raging: Boolean get() = breed.rages && enemy.hp * 2 <= enemy.maxHp
    val over: Boolean get() = outcome != Outcome.ONGOING

    /** Whether this fighter is asked for a sign instead of a word. */
    fun sign(seat: Int): Boolean = when (val i = intent) { Intent.Seal -> true; is Intent.Strike -> i.written && i.seat == seat; else -> false }

    /** Seats that are asked something in this round. A fallen fighter never holds up the others. */
    val activeSeats: List<Int> get() = fighters.filter { it.standing && (intent as? Intent.Strike)?.seat.let { aim -> aim == null || aim == it.seat } }.map { it.seat }

    /** Short fingerprint of everything that matters. Phones compare it after each round. */
    fun checksum(version: Int = RULES_VERSION): String {
        val text = buildString {
            append(version).append('|').append(seed).append('|').append(round).append('|').append(turns).append('|')
            append(randomState).append('|').append(outcome.name).append('|')
            append(enemy.hp).append(',').append(enemy.stance).append(',').append(enemy.openRounds).append(',').append(enemy.defense).append('|')
            fighters.forEach {
                append(it.seat).append(':').append(it.hp).append(':').append(it.potions).append(':').append(it.streak)
                append(if (it.tied) "t" else "").append(if (it.opened) "o" else "").append(if (it.spared) "s" else "").append(if (it.poised) "p" else "").append(';')
            }
            append('|')
            when (val i = intent) {
                is Intent.Yours -> append(if (i.small) "D" else "Y")
                is Intent.Strike -> append("S").append(i.seat).append(if (i.written) "w" else "")
                Intent.Sweep -> append("W")
                Intent.Seal -> append("C")
                is Intent.Heavy -> append("V").append(i.direction.name).append(i.wordSeat).append(i.not?.name.orEmpty()).append(if (i.notFirst) "f" else "")
            }
            append('|').append(breed.id).append(breed.phase)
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
    /** [weak] is the hit of a wrong answer. [spell] lands twice as hard, and nothing stops it. */
    data class Hit(val seat: Int, val damage: Int, val critical: Boolean, val weak: Boolean = false, val spell: Boolean = false) : FightEvent
    data class StanceBroken(val seat: Int) : FightEvent
    data class Healed(val seat: Int, val amount: Int) : FightEvent
    /** A blow landed. [half] of it was turned aside. */
    data class Struck(val seat: Int, val damage: Int, val half: Boolean) : FightEvent
    /** A blow was blocked. What still got through is [damage]. */
    data class Blocked(val seat: Int, val damage: Int) : FightEvent
    /** It ran into a block, which hits back. */
    data class Returned(val seat: Int, val damage: Int) : FightEvent
    data class Tied(val seat: Int) : FightEvent
    data class Freed(val seat: Int) : FightEvent
    data object Enraged : FightEvent
    data class Scattered(val seat: Int) : FightEvent
    /** The enemy drank from the wound. */
    data class Fed(val amount: Int) : FightEvent
    /** A plate broke off. [defense] is what is left. */
    data class Chipped(val seat: Int, val defense: Int) : FightEvent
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

/** [deeds] is how everybody answered. */
data class RoundResult(val round: Int, val state: FightState, val events: List<FightEvent>, val deeds: Map<Int, Deed> = emptyMap())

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
    /** A heavy blow comes every so many blows. */
    val heavyEvery: Int = 3,
    /** Chance in percent of a strike and of a sweep. What is left is the chance to harden. */
    val strikes: Int = 45,
    val sweeps: Int = 30,
    /** One strike is this many bites. */
    val bites: Int = 1,
    /** Whoever blocks a strike hits back, with so many percent of an attack, and shakes its stance. */
    val trips: Int = 0,
    /** A strike that lands ties the arms. The next right answer does little damage, but tears them free. */
    val ties: Boolean = false,
    /** Damage in percent that gets through while its stance holds. */
    val soft: Int = 100,
    /** Below half health, heavy blows come every second round. */
    val rages: Boolean = false,
    /** Its calls also say where the blow does not come from. */
    val denies: Boolean = false,
    /** Percent of the damage of a strike that heals it. A blocked one gives it nothing. */
    val feeds: Int = 0,
    /** A blocked strike scatters it, and the next hits land harder. */
    val scatters: Boolean = false,
    /** Every right answer breaks off this much defense, for good. */
    val chips: Int = 0,
    /** Every second time it is hardly there, and hits do half. A spell reaches it. */
    val fades: Boolean = false,
    /** A right answer while it makes itself small is a bow. It bows back, and that breaks its stance. */
    val bows: Boolean = false,
    /** While it makes itself small it heals so many percent of its health, unless an answer is right. */
    val mends: Int = 0,
    /** Every second time it is open like a roof. Little gets through then, but its stance suffers twice. */
    val folds: Boolean = false,
    /** A heavy blow that is blocked throws it off balance, and the next hits land harder. */
    val stumbles: Boolean = false,
    /** A wrong answer while it makes itself small brings a shock, with so many percent of its strength. */
    val shocks: Int = 0,
    /** What it does, one letter for each of its turns and then again: S strike, W sweep, D makes itself small, H heavy, C a burning sign. */
    val pattern: String = "",
    val rounds: Int = 14,
    /** What it turns into below [at] percent of its health. [fury] is its strength from then on, in percent of before. */
    val next: Breed? = null,
    val at: Int = 0,
    val fury: Int = 100,
    val phase: Int = 1,
) {
    companion object {
        val BOAR = Breed("boar")
        val WOLF = Breed("wolf", health = 232, attack = 128, stance = 100, heavyEvery = 4, strikes = 72, sweeps = 18, bites = 2, trips = 110, rounds = 14)
        val SPIDER = Breed("spider", health = 183, attack = 118, stance = 80, heavyEvery = 4, strikes = 74, sweeps = 12, ties = true, rounds = 15)
        val SLIME = Breed("slime", health = 164, attack = 123, stance = 60, defense = 0, heavyEvery = 4, strikes = 30, sweeps = 70, soft = 45, rounds = 16)
        val SALAMANDER = Breed("salamander", health = 183, attack = 100, stance = 120, defense = 20, strikes = 42, sweeps = 34, rages = true, denies = true, rounds = 16)

        val BATS = Breed("bats", health = 217, attack = 123, stance = 70, defense = 5, heavyEvery = 5, strikes = 60, sweeps = 30, feeds = 130, scatters = true, rounds = 16)
        val CRAB = Breed("crab", health = 183, attack = 103, stance = 170, defense = 180, heavyEvery = 4, strikes = 45, sweeps = 45, chips = 60, rounds = 18)
        val WISP = Breed("wisp", health = 174, attack = 118, stance = 70, defense = 10, heavyEvery = 5, strikes = 55, sweeps = 45, fades = true, rounds = 17)

        /** From here on enemies expect gear from the forge. */
        val KAPPA = Breed("kappa", health = 268, attack = 178, stance = 170, defense = 40, pattern = "SDWSDH", bows = true, mends = 12, rounds = 18)
        val UMBRELLA = Breed("umbrella", health = 261, attack = 167, stance = 80, defense = 10, heavyEvery = 4, strikes = 60, sweeps = 34, folds = true, rounds = 17)

        /** The coast, the temple and the wilds expect the best gear that one can make without them. */
        val OCTOPUS = Breed("octopus", health = 543, attack = 227, stance = 130, defense = 20, heavyEvery = 4, strikes = 66, sweeps = 34, bites = 2, ties = true, rounds = 18)
        val LION = Breed("lion", health = 451, attack = 227, stance = 230, defense = 260, pattern = "SDSWH", chips = 45, denies = true, rounds = 20)
        val TENGU = Breed("tengu", health = 584, attack = 185, stance = 120, defense = 30, heavyEvery = 2, strikes = 60, sweeps = 40, stumbles = true, denies = true, rounds = 18)
        val ONI = Breed("oni", health = 814, attack = 234, stance = 200, defense = 50, strikes = 45, sweeps = 40, trips = 130, rages = true, rounds = 22)

        val EEL = Breed("eel", health = 573, attack = 274, stance = 90, defense = 10, pattern = "SDWS", shocks = 120, rounds = 16)
        val MASK = Breed("mask", health = 466, attack = 248, stance = 90, defense = 10, pattern = "SCWSC", fades = true, rounds = 17)
        val SOLDIER = Breed("soldier", health = 524, attack = 248, stance = 170, defense = 150, pattern = "SDWH", bows = true, chips = 40, rounds = 17)

        /** The regent of the sunken city: first by the rules, then in the dark, then for herself. */
        val REGENT = Breed(
            "regent", health = 978, attack = 185, stance = 180, defense = 50, pattern = "SWHC", rounds = 28, phase = 1,
            next = Breed(
                "regent", health = 978, attack = 185, stance = 180, defense = 40, pattern = "SCWH", fades = true, rounds = 28, at = 66, phase = 2,
                next = Breed("regent", health = 978, attack = 185, stance = 180, defense = 10, pattern = "SWSCH", feeds = 90, rounds = 28, at = 33, fury = 115, phase = 3),
            ),
        )

        /** The old fire: it calls, it glows, it burns. */
        val DRAGON = Breed(
            "dragon", health = 1049, attack = 171, stance = 200, defense = 90, pattern = "SHWH", denies = true, rounds = 32, phase = 1,
            next = Breed(
                "dragon", health = 1049, attack = 171, stance = 200, defense = 70, pattern = "SDWC", shocks = 90, mends = 3, rounds = 32, at = 66, phase = 2,
                next = Breed("dragon", health = 1049, attack = 171, stance = 200, defense = 20, pattern = "HSCW", denies = true, rounds = 32, at = 30, fury = 115, phase = 3),
            ),
        )

        /** The clay guardian: first it repeats itself, then it writes, then it breaks. */
        val GUARDIAN = Breed(
            "guardian", health = 368, attack = 95, stance = 130, defense = 40, pattern = "SWH", rounds = 22, phase = 1,
            next = Breed(
                "guardian", health = 368, attack = 95, stance = 130, defense = 30, pattern = "CSWH", rounds = 22, at = 66, phase = 2,
                next = Breed("guardian", health = 368, attack = 95, stance = 130, defense = 0, pattern = "HSCW", rounds = 22, at = 33, fury = 125, phase = 3),
            ),
        )

        /** The final exam of a chapter. It is meant for somebody who knows nine of ten answers. */
        val EXAM = Breed("exam", health = 266, attack = 80, stance = 200, defense = 20, pattern = "SWS", rounds = 26)

        val all: Map<String, Breed> = listOf(BOAR, WOLF, SPIDER, SLIME, SALAMANDER, BATS, CRAB, WISP, KAPPA, UMBRELLA, GUARDIAN, OCTOPUS, LION, TENGU, ONI, EEL, MASK, SOLDIER, REGENT, DRAGON, EXAM).associateBy { it.id }
        fun of(id: String): Breed = all.getValue(id)
    }
}

/**
 * A fight in turns. When it is the turn of the fighters, a right answer is a hit and a wrong one only half of a half.
 * Right answers in a row make every hit harder and wear down the stance of the enemy. When that breaks, it misses its
 * turn. When it is the turn of the enemy, whoever answers in time blocks the blow.
 *
 * What the lessons add works by itself: a word strike makes every hit harder, a shield lets nothing through a block, a
 * counter hits back from it, and every fourth right answer in a row is a spell.
 */
object Fight {
    /** Extra defense of an open umbrella. */
    private const val ROOF = 120

    /** Enemy strength by group size, set by simulating thousands of fights (see FightTest). */
    private val ENEMY_HP = listOf(90, 176, 262, 346)
    private val ENEMY_ATTACK = listOf(28, 31, 33, 35)

    /** A hit grows with so many right answers in a row at most, by so many percent each. */
    const val STREAK = 5
    private const val RISE = 8

    /** One blow in so many carries a sign, for those who can read. */
    const val WRITTEN = 3

    /** A fight between equal standard fighters. */
    fun start(seed: Long, participants: Int): FightState = start(seed, List(participants) { Loadout() })

    /** The seat of a fighter is the position in [party]. [shape] is the health and the remedies that are left, if this is not the first fight of the day. */
    fun start(seed: Long, party: List<Loadout>, breed: Breed = Breed.BOAR, shape: List<Pair<Int, Int>>? = null): FightState {
        val participants = party.size
        require(participants in 1..MAX_PARTICIPANTS) { "1 to $MAX_PARTICIPANTS participants" }
        val hp = ENEMY_HP[participants - 1] * breed.health / 100
        val stance = (40 + 20 * (participants - 1)) * breed.stance / 100
        val fighters = party.mapIndexed { seat, l ->
            l.safe.let { Fighter(seat, hp = shape?.get(seat)?.first?.coerceIn(1, it.health) ?: it.health, potions = shape?.get(seat)?.second ?: it.potions, loadout = it, streak = maxOf(0, it.focus - 1) + if (Trait.CLEAR in it.traits) 2 else 0) }
        }
        return FightState(
            seed = seed, round = 1, randomState = SeededRandom(seed).state,
            enemy = Enemy(hp, maxHp = hp, stance, maxStance = stance, attack = ENEMY_ATTACK[participants - 1] * breed.attack / 100, defense = breed.defense),
            fighters = fighters, intent = Intent.Yours(), outcome = Outcome.ONGOING, breed = breed,
        )
    }

    /** What a missing or impossible answer counts as. */
    fun idle(state: FightState): Deed = if (state.yours) Deed.MISS else Deed.GRAZE

    fun isComplete(state: FightState, deeds: Map<Int, Deed>): Boolean = !state.over && state.activeSeats.all { it in deeds }

    /** Plays one round. The order in which answers arrive does not matter: they always apply by seat. */
    fun resolve(state: FightState, deeds: Map<Int, Deed?>): RoundResult {
        check(!state.over) { "The fight is over" }
        val random = SeededRandom(state.randomState)
        val events = mutableListOf<FightEvent>()
        val fighters = state.fighters.toMutableList()
        val done = state.activeSeats.associateWith { seat -> deeds[seat]?.takeIf { it.strikes == state.yours && (it != Deed.DRINK || state.fighters[seat].canDrink) } ?: idle(state) }
        var stunned = false
        var enemy = if (state.yours) yourTurn(state, done, fighters, random, events).let { (e, s) -> stunned = s; e } else itsTurn(state, done, fighters, random, events)

        var breed = state.breed
        breed.next?.takeIf { enemy.hp in 1..enemy.maxHp * it.at / 100 }?.let { n ->
            breed = n
            enemy = enemy.copy(attack = enemy.attack * n.fury / 100, defense = n.defense, stance = enemy.maxStance)
            events += FightEvent.Changed(n.phase)
        }

        val outcome = when {
            enemy.hp == 0 -> Outcome.WON
            fighters.none { it.standing } -> Outcome.LOST
            state.round >= breed.rounds * 2 -> Outcome.ENEMY_LEFT
            else -> Outcome.ONGOING
        }
        val after = state.copy(enemy = enemy, fighters = fighters, outcome = outcome, breed = breed)
        if (outcome != Outcome.ONGOING) {
            events += FightEvent.Ended(outcome)
            return RoundResult(state.round, after.copy(randomState = random.state), events, done)
        }
        if (after.raging && !state.raging) events += FightEvent.Enraged
        // The enemy has its turn after the fighters, unless its stance has just broken.
        val its = state.yours && !stunned
        val intent = if (its) nextIntent(state.turns + 1, random, fighters, breed, after.raging) else Intent.Yours()
        return RoundResult(state.round, after.copy(round = state.round + 1, turns = state.turns + if (its) 1 else 0, intent = intent, randomState = random.state), events, done)
    }

    private fun yourTurn(state: FightState, done: Map<Int, Deed>, fighters: MutableList<Fighter>, random: SeededRandom, events: MutableList<FightEvent>): Pair<Enemy, Boolean> {
        val breed = state.breed
        var enemy = state.enemy
        val open = enemy.openRounds > 0
        var broken = false
        enemy = enemy.copy(openRounds = maxOf(0, enemy.openRounds - 1))
        for ((seat, act) in done) if (act == Deed.DRINK) {
            val f = fighters[seat]
            val healed = minOf(f.loadout.healing, f.maxHp - f.hp)
            val belt = f.has(Trait.BITTER)
            fighters[seat] = f.copy(hp = f.hp + healed, potions = f.potions - 1, tied = f.tied && !belt, streak = f.streak + if (belt) 1 else 0)
            events += FightEvent.Healed(seat, healed)
        }
        for ((seat, act) in done) {
            if (act == Deed.DRINK || enemy.hp == 0) continue
            val f = fighters[seat]
            val right = act == Deed.HIT
            val streak = if (right) f.streak + 1 else 0
            val lucky = random.below(100) < f.loadout.critical
            val spread = random.between(90, 110)
            val critical = right && (lucky || !f.opened && f.has(Trait.FIRST))
            val spell = right && f.spellNext
            var damage = f.loadout.attack * spread / 100
            if (f.has(Trait.RECKLESS)) damage = damage * 125 / 100
            damage = if (right) damage * (100 + RISE * minOf(STREAK, f.streak) + if (Choice.WORD in f.loadout.skills) 12 else 0) / 100 else damage / 4
            if (spell) damage *= 2
            else {
                val sharp = f.has(Trait.PIERCE)
                damage = damage * 100 / (100 + (if (sharp) 0 else enemy.defense) + if (state.unfolded) ROOF else 0)
                if (state.small && !sharp || state.faded) damage /= 2
                if (!open) damage = damage * breed.soft / 100
                if (f.tied) damage /= 3
            }
            if (open) damage = damage * 3 / 2
            if (critical) damage = damage * 3 / 2
            if (f.poised) damage = damage * 3 / 2
            damage = maxOf(1, damage)
            // Right answers wear it down. Whatever is stiff, tied or stretched gives way twice as fast.
            val push = if (!right) 0 else 12 * f.loadout.breaking / 100 * (if (state.small || state.unfolded || f.tied) 2 else 1) + if (f.has(Trait.SHAKER)) 6 else 0
            enemy = enemy.copy(hp = maxOf(0, enemy.hp - damage), stance = maxOf(0, enemy.stance - push))
            events += FightEvent.Hit(seat, damage, critical, weak = !right, spell = spell)
            if (right && f.has(Trait.ECHO) && streak % 3 == 0 && enemy.hp > 0) {
                enemy = enemy.copy(hp = maxOf(0, enemy.hp - damage))
                events += FightEvent.Hit(seat, damage, critical, spell = spell)
            }
            if (right && f.tied) events += FightEvent.Freed(seat)
            if (right && breed.chips > 0 && enemy.defense > 0) {
                enemy = enemy.copy(defense = maxOf(0, enemy.defense - breed.chips))
                events += FightEvent.Chipped(seat, enemy.defense)
            }
            fighters[seat] = f.copy(streak = streak, opened = true, poised = false, tied = f.tied && !right)
            if (!right && state.small && breed.shocks > 0 && enemy.hp > 0) {
                val hurt = minOf(f.hp - 1, enemy.attack * breed.shocks / 100 * 100 / (100 + f.loadout.defense) * f.loadout.taken / 100)
                if (hurt > 0) {
                    fighters[seat] = fighters[seat].copy(hp = f.hp - hurt)
                    events += FightEvent.Shocked(seat, hurt)
                }
            }
            val bowed = right && breed.bows && state.small && !broken
            if ((bowed || enemy.stance == 0) && enemy.hp > 0) {
                if (!broken) events += if (bowed) FightEvent.Bowed(seat) else FightEvent.StanceBroken(seat)
                broken = true
                enemy = enemy.copy(stance = enemy.maxStance, openRounds = 1)
            }
        }
        if (state.small && enemy.hp > 0 && done.values.none { it == Deed.HIT }) {
            val healed = minOf(enemy.maxHp * breed.mends / 100, enemy.maxHp - enemy.hp)
            if (healed > 0) {
                enemy = enemy.copy(hp = enemy.hp + healed)
                events += FightEvent.Mended(healed)
            }
        }
        return enemy to broken
    }

    private fun itsTurn(state: FightState, done: Map<Int, Deed>, fighters: MutableList<Fighter>, random: SeededRandom, events: MutableList<FightEvent>): Enemy {
        val breed = state.breed
        val intent = state.intent
        var enemy = state.enemy
        for ((seat, act) in done) {
            fun f() = fighters[seat]
            val percent = when (intent) { is Intent.Heavy -> 210; Intent.Seal -> 170; Intent.Sweep -> 90; else -> 130 }
            val bites = if (intent is Intent.Strike && act != Deed.BLOCK) breed.bites else 1
            repeat(bites) {
                val spread = random.between(90, 110)
                if (!f().standing) return@repeat
                val taken = f().loadout.taken * if (f().has(Trait.RECKLESS)) 110 else 100
                val full = enemy.attack * percent / bites / 100 * spread / 100 * 100 / (100 + f().loadout.defense) * taken / 10000
                val damage = when (act) { Deed.BLOCK -> if (Choice.SHIELD in f().loadout.skills) 0 else full / 6; Deed.GRAZE -> full / 2; else -> full }
                events += if (act == Deed.BLOCK) FightEvent.Blocked(seat, damage) else FightEvent.Struck(seat, damage, act == Deed.GRAZE)
                if (damage >= f().hp && f().hp > 1 && !f().spared && f().has(Trait.SECOND)) {
                    fighters[seat] = f().copy(hp = 1, spared = true)
                    events += FightEvent.Spared(seat)
                } else fighters[seat] = f().copy(hp = maxOf(0, f().hp - damage))
                if (!f().standing) events += FightEvent.Fell(seat)
                val fed = if (act == Deed.BLOCK || intent !is Intent.Strike) 0 else minOf(damage * breed.feeds / 100, enemy.maxHp - enemy.hp)
                if (fed > 0) {
                    enemy = enemy.copy(hp = enemy.hp + fed)
                    events += FightEvent.Fed(fed)
                }
            }
            if (!f().standing) continue
            if (act == Deed.BLOCK) {
                val strike = intent is Intent.Strike
                val back = (if (strike) breed.trips else 0) + (if (Choice.COUNTER in f().loadout.skills) 40 else 0) + if (strike && f().has(Trait.THORNS)) 40 else 0
                // Whatever comes back never ends a fight. That is left to the next answer.
                val damage = minOf(f().loadout.attack * back / 100 * 100 / (100 + enemy.defense), enemy.hp - 1)
                enemy = enemy.copy(hp = enemy.hp - maxOf(0, damage), stance = maxOf(1, enemy.stance - 6))
                if (damage > 0) events += FightEvent.Returned(seat, damage)
                if (strike && breed.scatters || intent is Intent.Heavy && breed.stumbles) {
                    enemy = enemy.copy(openRounds = 1)
                    events += FightEvent.Scattered(seat)
                }
                if (f().has(Trait.TURN)) fighters[seat] = f().copy(poised = true)
            } else if (act == Deed.OPEN && intent is Intent.Strike && breed.ties && !f().tied) {
                fighters[seat] = f().copy(tied = true)
                events += FightEvent.Tied(seat)
            }
        }
        return enemy
    }

    private fun nextIntent(turn: Int, random: SeededRandom, fighters: List<Fighter>, breed: Breed, raging: Boolean): Intent {
        val standing = fighters.filter { it.standing }.map { it.seat }
        val target = standing[random.below(standing.size)]
        val roll = random.below(100)
        val direction = Direction.entries[random.below(3)]
        val sign = random.below(WRITTEN) == 0
        val every = if (raging) 2 else breed.heavyEvery
        val fixed = breed.pattern.takeIf { it.isNotEmpty() }?.let { it[(turn - 1) % it.length] }
        fun strike() = Intent.Strike(target, written = sign && fighters[target].loadout.signs)
        return when {
            fixed == 'S' -> strike()
            fixed == 'W' -> Intent.Sweep
            fixed == 'D' -> Intent.Yours(small = true)
            fixed == 'C' -> Intent.Seal
            fixed == 'H' || turn % every == 0 -> Intent.Heavy(direction, wordSeat = standing[(if (fixed == null) turn / every else turn / breed.pattern.length) % standing.size]).let { heavy ->
                if (!breed.denies) heavy
                else heavy.copy(not = Direction.entries.filter { it != direction }[random.below(2)], notFirst = random.below(2) == 0)
            }
            turn == 1 || roll < breed.strikes -> strike()
            roll < breed.strikes + breed.sweeps -> Intent.Sweep
            else -> Intent.Yours(small = true)
        }
    }
}
