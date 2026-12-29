package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.DigEnd
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Lode
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Shaft
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Trait
import kotlin.random.Random

/*
 * Under the hill: shafts that one digs alone, and the way through the old mine. A shaft and a run are not
 * saved. Whoever closes the game climbs out, and what a shaft gave is only paid at its end.
 */

/** Which quarter of an hour it is. Veins and trails rest for the remaining one. */
private val Moment.quarter: Long get() = millis.floorDiv(Moment.DAY / 4)

const val WOOD = "branch.oak"

fun World.canDig(hero: Hero): Boolean = content.place(hero.place).veins.isNotEmpty() && can(hero, "mining") && pick(hero) != null

/** The best pick in the bag. */
fun World.pick(hero: Hero): Item? = hero.bag.keys.mapNotNull(content::find).filter { it.pick > 0 }.maxByOrNull { it.pick }

/** Whether the dust in this vein has settled since the last time. */
fun World.rested(hero: Hero, vein: String, now: Moment): Boolean = hero.days["vein.$vein"] != now.quarter

/** Opens a shaft. The vein needs a rest afterwards, however it ends. */
fun World.dig(hero: Hero, vein: String, now: Moment, random: Random): Pair<Result, Shaft>? {
    val v = content.veins[vein]?.takeIf { it.first.id == hero.place }?.second ?: return null
    if (!canDig(hero) || hero.skill(Skill.MINING) < v.skill || !rested(hero, vein, now)) return null
    val level = hand(hero, Skill.MINING) + 2 * (pick(hero)!!.pick - 1)
    val shaft = Digging.open(random.nextLong(), v.rock, v.lodes.map { Lode(it.item, it.weight, it.from) }, level, Trait.EAR in traits(hero))
    return change(hero) { here = here.copy(days = here.days + ("vein.$vein" to now.quarter)) } to shaft
}

/** One stroke. Props come out of the bag. */
fun World.stroke(hero: Hero, shaft: Shaft, stroke: Stroke): Pair<Result, Shaft> {
    if (shaft.over || stroke == Stroke.PROP && hero.count(WOOD) == 0) return Result(hero) to shaft
    val r = if (stroke == Stroke.PROP) change(hero) { remove(WOOD, 1) } else Result(hero)
    return r to Digging.stroke(shaft, stroke)
}

/** Brings everything to daylight. */
fun World.surface(hero: Hero, shaft: Shaft, now: Moment): Result {
    if (!shaft.over) return Result(hero)
    return change(hero) {
        var spilled = false
        shaft.found.groupingBy { it }.eachCount().forEach { (item, count) -> if (here.count(item) == 0 && space(here) <= 0) spilled = true else give(item, count) }
        if (spilled) news += News.Said("Your bag was full, so some of it stayed in the cart.")
        practise(Skill.MINING, 8 + 3 * shaft.depth + if (shaft.end == DigEnd.BURIED) 0 else 4)
        experience((6 + 2 * shaft.depth) * fading("dig", now) / 100)
        if (shaft.found.isNotEmpty()) deed("dig", shaft.found.first())
    }
}

// ---- The old mine

/** Runs that the hero may start, as ids for [Delve]. Depth opens one by one. */
fun World.runs(hero: Hero): List<String> {
    if (!content.place(hero.place).mine) return emptyList()
    fun open(step: String) = step in hero.doneSteps || next(hero, step)
    return buildList {
        if (open(content.depths.gallery) && content.depths.deep !in hero.doneSteps) add("gallery")
        if (open(content.depths.deep)) for (d in 0..minOf(Delve.DEEPEST, hero.depth + 1)) add(Delve.id("deep", d))
    }
}

/** What [loot] is worth down there. Everyone rolls for themselves, so nobody competes for anything. */
private fun World.Change.unpack(loot: Loot, depth: Int, random: Random) {
    fun one(vararg table: Pair<String, Int>) { var roll = random.nextInt(table.sumOf { it.second }); give(table.first { roll -= it.second; roll < 0 }.first, 1) }
    when (loot) {
        Loot.ORE -> one("ore.iron" to 5, "ore.copper" to 4, "coal" to 4)
        Loot.GEM -> one("crystal" to 6, "garnet" to 2 + depth)
        Loot.CHEST -> { coins(18 + random.nextInt(12) + 5 * depth); if (random.nextInt(100) < 35 + 8 * depth) one("garnet" to 2, "silk" to 3, "clay" to 1 + depth, "remedy" to 3) }
        Loot.RELIC -> { give("clay", 1 + (depth + 1) / 2) }
    }
}

/** [key] works as in [World.afterFight]. The second run of a day finds half as much. [met] is every enemy on the way and how often it was beaten. */
fun World.afterDelve(hero: Hero, id: String, key: String, end: DelveEnd, loot: List<Loot>, chambers: Int, used: Int, now: Moment, random: Random, met: Map<String, Int> = emptyMap()): Result {
    val claim = "fight.$key"
    if (claim in hero.claimed) return Result(hero)
    val depth = Delve.depth(id)
    return change(hero) {
        claim(claim)
        here = here.copy(meal = null, mealUntil = 0, foes = here.foes + met.mapValues { (foe, wins) -> (here.foes[foe] ?: 0) + wins })
        met.keys.forEach { learn(content.enemies.getValue(it).word) }
        if (used > 0) remove(World.REMEDY, minOf(used, here.count(World.REMEDY)))
        val share = 40 + share("delve", now) * 6 / 10
        loot.filterIndexed { i, _ -> i * share / 100 != (i + 1) * share / 100 }.forEach { unpack(it, depth, random) }
        experience(chambers * (11 + 2 * depth) * share / 100 + if (end == DelveEnd.CLEARED && id != "gallery") 60 * share / 100 else 0)
        if (end != DelveEnd.CLEARED) return@change
        if (id != "gallery" && depth > here.depth) {
            here = here.copy(depth = depth)
            if (depth in TROPHIES) give(TROPHIES.getValue(depth), 1)
        }
        deed("delve", id)
    }
}

/** For the first time at this depth. */
internal val TROPHIES = mapOf(1 to "ring.onyx", 3 to "charm.haniwa", 5 to "lantern.deep")
