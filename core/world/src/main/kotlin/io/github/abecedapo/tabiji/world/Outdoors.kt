package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Trait
import kotlin.random.Random

/*
 * Gathering. A walk has three stops. At each one the gatherer follows a hint, sometimes tells two
 * plants apart, and decides how much to leave. What is left decides how fast the patch grows back.
 */

/** A walk in progress. It is not saved: everything that was picked is in the bag at once. */
data class Walk(
    val place: String, val stop: Int, val offers: List<String>, val visited: Set<String> = emptySet(),
    /** The patch in front of the hero. */
    val at: String? = null,
    /** Two plants to choose from. The right one is on the left, or not. */
    val rightFirst: Boolean? = null,
    val found: Map<String, Int> = emptyMap(),
    /** What the last stop was like. */
    val told: String? = null,
) {
    val over: Boolean get() = stop > STOPS || (offers.isEmpty() && at == null)

    companion object {
        const val STOPS = 3
    }
}

data class Walked(val result: Result, val walk: Walk)

object Outdoors {
    const val FULL = 3

    /** Days until something grows again where nothing was left. */
    const val BARE = 4
}

/** Pieces that grow at a patch right now, from 0 to 3. */
fun World.growth(hero: Hero, patch: String, now: Moment): Int {
    val g = hero.patches[patch] ?: return Outdoors.FULL
    val days = (now.day - g.day).coerceAtLeast(0)
    return if (g.left == 0) (if (days >= Outdoors.BARE) Outdoors.FULL else 0) else minOf(Outdoors.FULL.toLong(), g.left + days).toInt()
}

/** Whether this place has anything to gather. */
fun World.canGather(hero: Hero): Boolean = content.place(hero.place).patches.isNotEmpty() && can(hero, "gathering")

/** Patches at this place that can be used now. */
fun World.growing(hero: Hero, now: Moment): List<Patch> = content.place(hero.place).patches
    .filter { (it.time.isEmpty() || now.part in it.time) && (it.tool == null || hero.count(it.tool) > 0) && growth(hero, it.id, now) > 0 }

/** Sets out. The first walk of a day also brings what lies around, see [World.search]. */
fun World.walk(hero: Hero, now: Moment, random: Random): Walked {
    val around = search(hero, now, random)
    val found = around.news.filterIsInstance<News.Got>().groupBy { it.item }.mapValues { (_, l) -> l.sumOf { it.count } }
    return Walked(around, Walk(hero.place, 1, offers(around.hero, emptySet(), now, random), found = found))
}

private fun World.offers(hero: Hero, visited: Set<String>, now: Moment, random: Random) =
    growing(hero, now).map { it.id }.filter { it !in visited }.shuffled(random).take(3)

/** Goes to a patch. If something there looks alike, the walk waits for [tell]. */
fun World.approach(walk: Walk, patch: String, random: Random): Walk =
    if (patch !in walk.offers) walk
    else walk.copy(at = patch, told = null, rightFirst = if (content.patches.getValue(patch).second.twin == null) null else random.nextBoolean())

/** Decides between two plants. A mistake costs the stop, and teaches the difference. */
fun World.tell(hero: Hero, walk: Walk, first: Boolean, now: Moment, random: Random): Walked {
    val patch = walk.at?.let { content.patches.getValue(it).second } ?: return Walked(Result(hero), walk)
    if (first == walk.rightFirst) return Walked(change(hero) { practise(Skill.GATHERING, 4) }, walk.copy(rightFirst = null, told = null))
    val r = change(hero) { practise(Skill.GATHERING, 2); patch.twin?.let { learn(it.word) } }
    return Walked(r, on(r.hero, walk, patch.id, now, random, patch.twin?.tell))
}

/** Pieces for leaving enough, and for taking everything. */
fun World.harvest(hero: Hero, patch: String, now: Moment): Pair<Int, Int> = growth(hero, patch, now).let { (it - 1).coerceAtLeast(0) to it }

/** Picks. Leaving enough brings less now, but the patch is full again after two days. */
fun World.pick(hero: Hero, walk: Walk, all: Boolean, now: Moment, random: Random): Walked {
    val patch = walk.at?.let { content.patches.getValue(it).second } ?: return Walked(Result(hero), walk)
    if (walk.rightFirst != null) return Walked(Result(hero), walk)
    val (some, every) = harvest(hero, patch.id, now)
    if (!all && some == 0) return Walked(Result(hero), walk)
    if (hero.count(patch.item) == 0 && space(hero) <= 0) return Walked(Result(hero, listOf(News.Said("Your bag is full. Sell or give something away first."))), walk)
    val luck = if (random.nextInt(100) < 5 * hand(hero, Skill.GATHERING) + if (Trait.GREEN in traits(hero)) 30 else 0) 1 else 0
    val count = (if (all) every else some) + luck
    val left = growth(hero, patch.id, now)
    val r = change(hero) {
        here = here.copy(patches = here.patches + (patch.id to Growth(if (all) 0 else 1.coerceAtMost(left), now.day)), seen = here.seen + "patch.${patch.id}")
        give(patch.item, count)
        practise(Skill.GATHERING, if (all) 5 else 8)
        experience(6 * fading("gather", now) / 100)
        deed("gather", patch.item)
    }
    val next = walk.copy(found = walk.found + (patch.item to (walk.found[patch.item] ?: 0) + count))
    return Walked(r, on(r.hero, next, patch.id, now, random, if (all) "Nothing is left here. It needs ${Outdoors.BARE} days." else "Enough is left to grow back in two days."))
}

private fun World.on(hero: Hero, walk: Walk, patch: String, now: Moment, random: Random, told: String?): Walk {
    val visited = walk.visited + patch
    return walk.copy(stop = walk.stop + 1, at = null, rightFirst = null, visited = visited, told = told, offers = if (walk.stop >= Walk.STOPS) emptyList() else offers(hero, visited, now, random))
}
