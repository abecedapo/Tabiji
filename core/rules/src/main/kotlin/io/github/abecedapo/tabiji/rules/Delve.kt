package io.github.abecedapo.tabiji.rules

/*
 * A way through the old mine, for one to four people: chambers one after another, and between them a choice
 * of doors. Like a fight it is only a seed and a list of moves, so every device builds the same mine.
 * Health and remedies have to last for the whole way. Whoever turns back keeps everything.
 */

enum class Chamber { FIGHT, LOCK, TRAP, HOARD, VEIN, CAMP, BOSS }

/** A chamber behind a door. [what] is the enemy or the trap in it. */
data class Door(val chamber: Chamber, val what: String = "")

/** Every trap shows itself to those who look, and one of three ways is the right one. Its texts are in the world. */
enum class Trap(val right: Int) {
    DUST(2), GAS(0), WATER(1), WIRE(0), SPIKES(2), ECHO(1),
    TIDE(1), MURAL(2), PLATES(0), MIRROR(1), STATUES(2), CURRENT(0),
}

/** Everything that lives and waits in one of the places below. */
class Warren(val id: String, val enemies: List<String>, val boss: Breed, val traps: List<Trap>)

/** A way through one of them. F fight, L lock, C camp, B the last one, and a question mark where one chooses. */
class Route(val warren: Warren, val plan: String)

/** What a chamber leaves behind for one seat. What it is worth is the business of the world. */
enum class Loot { ORE, GEM, CHEST, RELIC }

/** Rules that make the way harder. A deeper run has more of them. */
enum class Twist(val title: String, val text: String) {
    HARDY("Thick skin", "Everything down here has a quarter more health."),
    THIRST("Stale water", "Remedies restore only half."),
    COLD("Cold camp", "Rest gives back only half."),
    LOOSE("Loose stones", "Rock falls twice as easily, and it hurts more."),
    DARK("Short lamps", "You see only one door at a time."),
}

/** A stone with a picture on it. One of them opens the way. */
data class Stone(val thing: String, val colour: String, val large: Boolean)

/** A door that only opens for somebody who understands. [reader] sees the [clue], [hands] sees the stones. */
data class Lock(val reader: Int, val hands: Int, val clue: String, val meaning: String, val stones: List<Stone>, val right: Int, /** The words in it, for whoever wants to look them up. */ val words: List<String> = emptyList())

/** Makes locks that fit what everyone has learned. The texts live in core/learn, because this module knows no language. */
fun interface Locksmith { fun lock(random: SeededRandom, levels: List<Set<String>>, reader: Int, hands: Int, hard: Boolean): Lock }

data class Delver(val seat: Int, val hp: Int, val potions: Int, val loadout: Loadout) {
    fun hurt(percent: Int): Delver = copy(hp = maxOf(1, hp - maxOf(1, loadout.health * percent / 100)))
    fun heal(percent: Int): Delver = copy(hp = minOf(loadout.health, hp + loadout.health * percent / 100))
}

enum class DelveEnd { CLEARED, LEFT, FELL }

data class Found(val seat: Int, val loot: Loot)

data class DelveState(
    val id: String, val seed: Long, val turn: Int, val random: Long, val depth: Int, val twists: List<Twist>,
    val route: String, /** How many chambers are behind the party. */ val at: Int,
    val party: List<Delver>, val levels: List<Set<String>>,
    /** Doors to choose from, or empty inside a chamber. */
    val doors: List<Door> = emptyList(),
    val here: Door? = null,
    val fight: FightState? = null, val lock: Lock? = null,
    /** How often the rock was hit, and who still digs. */
    val digs: Int = 0, val digging: Set<Int> = emptySet(),
    val loot: List<Found> = emptyList(), val end: DelveEnd? = null,
) {
    val over: Boolean get() = end != null

    /** Whose word counts when two people want different doors. */
    val leader: Int get() = at % party.size

    /** Who has to move before the turn can end. */
    val seats: List<Int>
        get() = when {
            over -> emptyList()
            fight != null -> fight.activeSeats
            lock != null -> listOf(lock.hands)
            here?.chamber == Chamber.VEIN -> digging.sorted()
            else -> party.map { it.seat }
        }

    fun checksum(): String {
        val text = buildString {
            append(Delve.VERSION).append('|').append(id).append('|').append(turn).append('|').append(random).append('|').append(at).append('|').append(end).append('|')
            party.forEach { append(it.hp).append(',').append(it.potions).append(',').append(it.loadout.attack).append(';') }
            append('|').append(doors).append('|').append(here).append('|').append(fight?.checksum()).append('|').append(lock).append('|').append(digs).append(digging).append('|').append(loot)
        }
        var h = -0x340d631b7bdddcdbL
        for (b in text.encodeToByteArray()) h = (h xor (b.toLong() and 0xff)) * 0x100000001b3L
        return java.lang.Long.toHexString(h).padStart(16, '0')
    }
}

/** What happened in a turn, for the texts on the screen. */
sealed interface DelveEvent {
    data class Entered(val door: Door) : DelveEvent
    data class Opened(val good: Boolean) : DelveEvent
    data class Passed(val seat: Int, val good: Boolean) : DelveEvent
    data class Took(val seat: Int, val loot: Loot) : DelveEvent
    /** The chest had teeth, or the ceiling came down. */
    data class Hurt(val seat: Int, val amount: Int) : DelveEvent
    data class Rested(val seat: Int, val amount: Int) : DelveEvent
    data class Sharpened(val seat: Int) : DelveEvent
    data class Stood(val seat: Int) : DelveEvent
    data class Ended(val end: DelveEnd) : DelveEvent
}

data class DelveTurn(val turn: Int, val before: DelveState, val moves: Map<Int, String>, val events: List<DelveEvent>, val fight: RoundResult?, val state: DelveState)

class Delve(private val locksmith: Locksmith) {

    fun start(id: String, seed: Long, party: List<Loadout>, levels: List<Set<String>>): DelveState {
        val random = SeededRandom(seed)
        val depth = depth(id)
        val twists = Twist.entries.toMutableList().let { all -> List(minOf(depth, all.size)) { all.removeAt(random.below(all.size)) } }
        val delvers = party.mapIndexed { i, l -> l.safe.let { if (Twist.THIRST in twists) it.copy(healing = maxOf(1, it.healing / 2)) else it }.let { Delver(i, it.health, it.potions, it) } }
        val state = DelveState(id, seed, 1, 0, depth, twists.sorted(), route(id).plan, 0, delvers, levels)
        return next(state, random).let { it.copy(random = random.state) }
    }

    /** Moves are numbers in a chamber and choices in a fight. A missing one is a guard, and that is always the careful way. */
    fun resolve(s: DelveState, moves: Map<Int, String>): DelveTurn {
        check(!s.over)
        val random = SeededRandom(s.random)
        val events = mutableListOf<DelveEvent>()
        var result: RoundResult? = null
        fun pick(seat: Int, otherwise: Int, last: Int) = moves[seat]?.toIntOrNull()?.takeIf { it in 0..last } ?: otherwise
        val after = when {
            s.fight != null -> {
                result = Fight.resolve(s.fight, moves.mapValues { (_, m) -> runCatching { Choice.of(m) }.getOrDefault(Choice.GUARD) })
                fought(s, result.state, events)
            }
            s.doors.isNotEmpty() -> {
                val votes = s.seats.associateWith { pick(it, 0, LEAVE).let { v -> if (v == LEAVE) v else minOf(v, s.doors.lastIndex) } }
                if (votes.values.all { it == LEAVE }) end(s, DelveEnd.LEFT, events)
                else {
                    val wanted = votes[s.leader].takeIf { it != LEAVE } ?: votes.values.first { it != LEAVE }
                    enter(s, s.doors[wanted!!], random, events)
                }
            }
            else -> chamber(s, random, events, ::pick)
        }
        val state = after.copy(turn = s.turn + 1).let { if (!it.over && it.here == null && it.doors.isEmpty()) next(it, random) else it }
        return DelveTurn(s.turn, s, moves, events, result, state.copy(random = random.state))
    }

    private fun chamber(s: DelveState, random: SeededRandom, events: MutableList<DelveEvent>, pick: (Int, Int, Int) -> Int): DelveState {
        val loose = if (Twist.LOOSE in s.twists) 2 else 1
        return when (s.here!!.chamber) {
            Chamber.LOCK -> {
                val good = pick(s.lock!!.hands, -1, s.lock.stones.lastIndex) == s.lock.right
                events += DelveEvent.Opened(good)
                // A wrong stone opens as well, but whatever lay behind it is crushed.
                done(if (good) s.party.fold(s) { a, p -> a.take(p.seat, Loot.CHEST, events) } else s)
            }
            Chamber.TRAP -> {
                val trap = Trap.valueOf(s.here.what)
                done(s.party.fold(s) { a, p ->
                    val good = pick(p.seat, -1, 2) == trap.right
                    events += DelveEvent.Passed(p.seat, good)
                    if (good) a.take(p.seat, Loot.ORE, events) else a.hurt(p.seat, 16 * if (loose == 2) 3 else 2, 2, events)
                })
            }
            Chamber.HOARD -> done(s.party.fold(s) { a, p ->
                // Drawn for everyone, so nobody learns anything from the choice of the other.
                val teeth = random.below(100) < 40
                when (pick(p.seat, 2, 2)) {
                    0 -> a.take(p.seat, Loot.ORE, events)
                    1 -> if (teeth) a.hurt(p.seat, 20, 1, events) else a.take(p.seat, Loot.CHEST, events).take(p.seat, Loot.GEM, events)
                    else -> a
                }
            })
            Chamber.VEIN -> {
                val on = s.digging.filter { pick(it, 1, 1) == 0 }.toSet()
                val falls = on.isNotEmpty() && random.below(100) < (8 + 16 * s.digs) * loose
                val dug = when {
                    falls -> on.fold(s) { a, seat -> a.hurt(seat, 14, 1, events) }
                    else -> on.fold(s) { a, seat -> a.take(seat, if (s.digs >= 2) Loot.GEM else Loot.ORE, events) }
                }
                if (falls || on.isEmpty() || s.digs + 1 >= 5) done(dug) else dug.copy(digs = s.digs + 1, digging = on)
            }
            Chamber.CAMP -> {
                val rest = if (Twist.COLD in s.twists) 20 else 40
                val votes = s.party.associate { it.seat to pick(it.seat, 0, LEAVE) }
                if (votes.values.all { it == LEAVE }) return end(s, DelveEnd.LEFT, events)
                done(s.party.fold(s) { a, p ->
                    when (votes[p.seat]) {
                        1 -> { events += DelveEvent.Sharpened(p.seat); a.change(p.seat) { it.copy(loadout = it.loadout.copy(attack = it.loadout.attack * 115 / 100)) } }
                        2 -> a.party.fold(a) { b, q -> b.rest(q.seat, rest / 2, events) }
                        else -> a.rest(p.seat, rest, events)
                    }
                })
            }
            Chamber.FIGHT, Chamber.BOSS -> error("Fights have their own turns")
        }
    }

    private fun fought(s: DelveState, f: FightState, events: MutableList<DelveEvent>): DelveState {
        if (!f.over) return s.copy(fight = f)
        val back = s.copy(fight = null, party = s.party.map { p -> f.fighters[p.seat].let { p.copy(hp = it.hp, potions = it.potions) } })
        if (f.outcome == Outcome.LOST) return end(back, DelveEnd.FELL, events)
        // Whoever fell gets up again, as long as somebody was left to win.
        val up = back.copy(party = back.party.map { p -> if (p.hp > 0) p else { events += DelveEvent.Stood(p.seat); p.copy(hp = maxOf(1, p.loadout.health / 5)) } })
        val boss = s.here!!.chamber == Chamber.BOSS
        if (f.outcome == Outcome.ENEMY_LEFT) return if (boss) end(up, DelveEnd.LEFT, events) else done(up)
        val paid = up.party.fold(up) { a, p -> if (boss) a.take(p.seat, Loot.RELIC, events).take(p.seat, Loot.CHEST, events) else a.take(p.seat, Loot.ORE, events).take(p.seat, Loot.ORE, events) }
        return done(paid)
    }

    private fun DelveState.take(seat: Int, loot: Loot, events: MutableList<DelveEvent>): DelveState { events += DelveEvent.Took(seat, loot); return copy(loot = this.loot + Found(seat, loot)) }
    private fun DelveState.change(seat: Int, by: (Delver) -> Delver) = copy(party = party.map { if (it.seat == seat) by(it) else it })
    private fun DelveState.hurt(seat: Int, percent: Int, parts: Int, events: MutableList<DelveEvent>): DelveState =
        change(seat) { it.hurt(percent / parts) }.also { events += DelveEvent.Hurt(seat, party[seat].hp - it.party[seat].hp) }
    private fun DelveState.rest(seat: Int, percent: Int, events: MutableList<DelveEvent>): DelveState =
        change(seat) { it.heal(percent) }.also { a -> (a.party[seat].hp - party[seat].hp).takeIf { it > 0 }?.let { events += DelveEvent.Rested(seat, it) } }

    /** Leaves the chamber. */
    private fun done(s: DelveState) = s.copy(at = s.at + 1, here = null, lock = null, fight = null, digs = 0, digging = emptySet())

    /** Whoever falls loses half of the find, everyone else keeps all of it. */
    private fun end(s: DelveState, end: DelveEnd, events: MutableList<DelveEvent>): DelveState {
        events += DelveEvent.Ended(end)
        val kept = if (end != DelveEnd.FELL) s.loot else s.party.flatMap { p -> s.loot.filter { it.seat == p.seat }.let { it.take((it.size + 1) / 2) } }
        return s.copy(end = end, here = null, doors = emptyList(), lock = null, fight = null, loot = kept)
    }

    /** What comes after a chamber: the next one, or a choice. */
    private fun next(s: DelveState, random: SeededRandom): DelveState = when (s.route.getOrNull(s.at)) {
        null -> s.copy(end = DelveEnd.CLEARED)
        'F' -> enter(s, Door(Chamber.FIGHT, enemy(s, random)), random, null)
        'L' -> enter(s, Door(Chamber.LOCK), random, null)
        'C' -> enter(s, Door(Chamber.CAMP), random, null)
        'B' -> enter(s, Door(Chamber.BOSS, route(s.id).warren.boss.id), random, null)
        else -> {
            val kinds = mutableListOf(Chamber.TRAP, Chamber.HOARD, Chamber.VEIN, Chamber.LOCK, Chamber.FIGHT)
            fun door() = kinds.removeAt(random.below(kinds.size)).let { k ->
                Door(k, when (k) { Chamber.TRAP -> route(s.id).warren.traps.let { it[random.below(it.size)].name }; Chamber.FIGHT -> enemy(s, random); else -> "" })
            }
            val doors = listOf(door(), door())
            s.copy(doors = if (Twist.DARK in s.twists) doors.take(1) else doors)
        }
    }

    private fun enemy(s: DelveState, random: SeededRandom) = route(s.id).warren.enemies.let { it[random.below(it.size)] }

    private fun enter(s: DelveState, door: Door, random: SeededRandom, events: MutableList<DelveEvent>?): DelveState {
        events?.add(DelveEvent.Entered(door))
        val inside = s.copy(doors = emptyList(), here = door)
        return when (door.chamber) {
            Chamber.LOCK -> {
                // The one who reads changes, and with two people the other one stands at the stones.
                val reader = s.at % s.party.size
                inside.copy(lock = locksmith.lock(random, s.levels, reader, (reader + 1) % s.party.size, hard = s.at >= 5))
            }
            Chamber.VEIN -> inside.copy(digging = s.party.map { it.seat }.toSet())
            Chamber.FIGHT, Chamber.BOSS -> {
                val breed = Breed.of(door.what)
                val percent = (if (door.chamber == Chamber.BOSS) 100 else 72) * (100 + 9 * s.depth) / 100 * (if (Twist.HARDY in s.twists) 125 else 100) / 100
                inside.copy(fight = Fight.start(random.nextLong(), s.party.map { it.loadout }, breed.sized(percent), s.party.map { it.hp to it.potions }))
            }
            else -> inside
        }
    }

    /** The same enemy with more or less health. */
    private fun Breed.sized(percent: Int): Breed = copy(health = health * percent / 100, next = next?.sized(percent))

    companion object {
        /** Raise this whenever the same seed and moves would end differently. */
        const val VERSION = 1

        /** The move that means: enough, back into the daylight. */
        const val LEAVE = 3
        const val DEEPEST = 5

        val MINE = Warren("mine", listOf("bats", "crab", "wisp"), Breed.GUARDIAN, listOf(Trap.DUST, Trap.GAS, Trap.WATER, Trap.WIRE, Trap.SPIKES, Trap.ECHO))
        val HALLS = Warren("halls", listOf("eel", "mask", "soldier"), Breed.REGENT, listOf(Trap.TIDE, Trap.MURAL, Trap.PLATES, Trap.MIRROR, Trap.STATUES, Trap.CURRENT))
        val ROUTES = mapOf("gallery" to Route(MINE, "F?L?F"), "deep" to Route(MINE, "F?L?F?CLB"), "flood" to Route(HALLS, "?FL?F"), "throne" to Route(HALLS, "FL?F?CL?B"))
        fun route(id: String): Route = ROUTES.getValue(id.substringBefore('.'))

        /** The id carries the depth, such as deep.2. */
        fun depth(id: String): Int = id.substringAfter('.', "0").toInt()
        fun id(route: String, depth: Int): String = if (depth == 0) route else "$route.$depth"
    }
}
