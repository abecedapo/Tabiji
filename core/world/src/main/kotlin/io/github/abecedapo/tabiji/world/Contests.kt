package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Beast
import io.github.abecedapo.tabiji.rules.Contest
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Sparring
import kotlinx.serialization.Serializable

/*
 * Contests of the day and duels. Both use borrowed things, so they show what somebody can do and not what they own.
 * The village always takes part, so nobody needs a friend for either of them.
 */

/** Somebody who joins the contests. [skills] says in percent how often they do the right thing. */
@Serializable
data class Villager(val being: String, /** They are met once this place is known. */ val place: String, val skills: Map<Discipline, Int>)

/** Somebody to spar with. Each of them waits until the one before was beaten. */
@Serializable
data class Rival(
    val being: String, val place: String, val habits: List<Int>, val reads: Int, val coins: Int, val xp: Int,
    val text: String, val won: String, val lost: String, val gives: Map<String, Int> = emptyMap(),
) {
    val sparring: Sparring get() = Sparring(habits, reads)
}

/** The result in a contest of one day. [sent] once the friends can see it. */
@Serializable
data class Entry(val day: Long, val points: Int, val rank: Int, val sent: Boolean = false)

/** One line of the table. */
data class Placed(val name: String, val points: Int, val being: String? = null, val friend: String? = null, val me: Boolean = false)

/** What everybody meets on this [day]. */
data class Meeting(val day: Long, val discipline: Discipline, val fish: List<Fish> = emptyList(), val quarries: List<Quarry> = emptyList())

/** Contests change at the same moment for everybody, wherever they live. */
val Moment.contestDay: Long get() = Math.floorDiv(millis, 86_400_000L)

fun World.meeting(day: Long, discipline: Discipline): Meeting {
    val random = SeededRandom(Contest.seed(day, discipline, 99))
    return when (discipline) {
        // From easy to hard, and never the same three as yesterday.
        Discipline.FISHING -> Meeting(day, discipline, fish = listOf(1..2, 2..3, 3..5).fold(emptyList()) { all, strengths ->
            all + content.fish.values.filter { it.strength in strengths && it !in all && it.weight > 0 }.sortedBy { it.id }.let { it[random.below(it.size)] }
        })
        Discipline.TRACKING -> Meeting(day, discipline, quarries = content.quarries.values.sortedBy { it.id }.toMutableList().let { all -> List(discipline.tries) { all.removeAt(random.below(all.size)) } }.sortedBy { it.skill })
        Discipline.WORDS -> Meeting(day, discipline)
    }
}

/** Whether somebody has learned enough to take part. */
fun World.canEnter(hero: Hero, discipline: Discipline): Boolean = when (discipline) {
    Discipline.FISHING -> can(hero, "fishing")
    Discipline.TRACKING -> can(hero, "tracking")
    Discipline.WORDS -> hero.learned.isNotEmpty()
}

/** The two signs at the beginning of a trail. They lie the same way for everybody. */
fun Meeting.trail(attempt: Int): Trail = Contest.seed(day, discipline, attempt).let { Trail(quarries[attempt], it, SeededRandom(it xor 77L).below(2) == 0) }

/** The friends have seen these results. */
fun World.told(hero: Hero, entries: Map<String, Long>): Hero =
    if (entries.isEmpty()) hero else hero.copy(contests = hero.contests.mapValues { (id, e) -> if (entries[id] == e.day) e.copy(sent = true) else e })

fun World.entered(hero: Hero, discipline: Discipline, day: Long): Entry? = hero.contests[discipline.id]?.takeIf { it.day == day }

/** Four people from the village, different ones every day. */
fun World.villagers(hero: Hero, day: Long, discipline: Discipline): List<Placed> {
    val meeting = meeting(day, discipline)
    val random = SeededRandom(Contest.seed(day, discipline, 98))
    val pool = content.villagers.filter { discipline in it.skills && it.place in hero.known }.toMutableList()
    return List(minOf(VILLAGERS, pool.size)) { pool.removeAt(random.below(pool.size)) }.map { v ->
        val who = content.villagers.indexOf(v)
        Placed(content.beings.getValue(v.being).name, Contest.villager(day, who, discipline, v.skills.getValue(discipline), meeting.fish.map { it.temper }, meeting.quarries.map { it.beast }), being = v.being)
    }
}

/** Best first. Whoever has the same points shares the place. */
fun ranking(all: List<Placed>): List<Pair<Int, Placed>> = all.sortedWith(compareByDescending<Placed> { it.points }.thenBy { !it.me }.thenBy { it.name }).let { sorted -> sorted.map { p -> sorted.count { it.points > p.points } + 1 to p } }

/** Takes part, once a day. The place among the villagers decides what it pays, so friends never cost each other anything. */
fun World.enter(hero: Hero, discipline: Discipline, day: Long, points: Int, now: Moment): Result {
    if (!canEnter(hero, discipline) || hero.contests[discipline.id]?.let { it.day >= day } == true) return Result(hero)
    val rank = villagers(hero, day, discipline).count { it.points > points } + 1
    return change(hero) {
        here = here.copy(contests = here.contests + (discipline.id to Entry(day, points, rank)))
        if (rank <= RIBBONS) (discipline.id + "." + rank).let { r -> here = here.copy(ribbons = here.ribbons + (r to (here.ribbons[r] ?: 0) + 1)) }
        coins(listOf(45, 28, 18).getOrElse(rank - 1) { 8 })
        experience(listOf(40, 30, 22).getOrElse(rank - 1) { 14 })
        deed("contest", discipline.id)
    }
}

// ---- Duels

/** Everybody in the order in which they take somebody seriously, and whether they do so already. */
fun World.rivals(hero: Hero): List<Pair<Rival, Boolean>> {
    var ready = true
    return content.rivals.filter { it.place in hero.known }.map { r -> (r to ready).also { if ((hero.duels[r.being] ?: 0) == 0) ready = false } }
}

/** [rival] is null for a duel with a friend. The first win against somebody is worth the most. */
fun World.afterDuel(hero: Hero, rival: Rival?, key: String, won: Boolean?, now: Moment): Result {
    if ("fight.$key" in hero.claimed) return Result(hero)
    return change(hero) {
        claim("fight.$key")
        val who = rival?.being ?: FRIENDS
        val first = won == true && (here.duels[who] ?: 0) == 0
        if (won == true) here = here.copy(duels = here.duels + (who to (here.duels[who] ?: 0) + 1))
        if (first && rival != null) {
            coins(rival.coins)
            rival.gives.forEach { (item, count) -> give(item, count) }
            experience(rival.xp)
        } else experience((if (won == true) 16 else 10) * fading("duel", now) / 100)
        deed("duel", who)
    }
}

private const val VILLAGERS = 4
private const val RIBBONS = 3

/** Duels with friends are counted under this name. */
const val FRIENDS = "friends"
