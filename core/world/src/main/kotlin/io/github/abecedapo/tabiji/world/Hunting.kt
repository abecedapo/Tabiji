package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Shot
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stalk
import io.github.abecedapo.tabiji.rules.StalkEnd
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.rules.Trait
import kotlin.random.Random

/*
 * Tracking. Two signs in the ground, and only one of them is fresh. Then it is wind, steps and patience, see
 * core/rules/Tracking. Whoever only looks learns more, whoever shoots brings something home.
 */

/** A trail that was found. The fresh sign is on the left, or not. */
data class Trail(val quarry: Quarry, val seed: Long, val freshFirst: Boolean)

/** Trails for one quarter of the day. Then the forest needs some quiet. */
const val TRAILS = 2

fun World.canTrack(hero: Hero): Boolean = content.place(hero.place).beasts.isNotEmpty() && can(hero, "tracking")

private val Moment.quarter: Long get() = millis.floorDiv(Moment.DAY / 4)

fun World.trailsLeft(hero: Hero, now: Moment): Int = TRAILS - if (hero.days["trail.${hero.place}"] == now.quarter) hero.wins["trail.${hero.place}"] ?: 0 else 0

/** Animals that can be here at this hour, for somebody with this skill. */
fun World.about(hero: Hero, part: DayPart): List<Quarry> =
    content.place(hero.place).beasts.map(content.quarries::getValue).filter { (it.time.isEmpty() || part in it.time) && it.skill <= hero.skill(Skill.TRACKING) }

fun World.follow(hero: Hero, now: Moment, random: Random): Pair<Result, Trail>? {
    val left = trailsLeft(hero, now)
    val here = about(hero, now.part)
    if (!canTrack(hero) || left <= 0 || here.isEmpty()) return null
    var roll = random.nextInt(here.sumOf { it.weight })
    val quarry = here.first { roll -= it.weight; roll < 0 }
    val key = "trail.${hero.place}"
    return Result(hero.copy(days = hero.days + (key to now.quarter), wins = hero.wins + (key to TRAILS - left + 1))) to Trail(quarry, random.nextLong(), random.nextBoolean())
}

/** [first] is the sign on the left. The wrong one costs three turns of light. */
fun World.approach(hero: Hero, trail: Trail, first: Boolean): Stalk {
    val bow = hero.worn[Slot.WEAPON]?.let { content.item(it) }
    // A bow reaches further. Everyone else throws, and has to come closer.
    val aim = if (bow?.by == Attribute.AGILITY && bow.twoHanded) 22 else 8
    return Tracking.start(trail.seed, trail.quarry.beast, hand(hero, Skill.TRACKING), aim + attribute(hero, Attribute.PERCEPTION), Trait.QUIET in traits(hero), lost = if (first == trail.freshFirst) 0 else 3)
}

/** The end of a hunt, whatever it was. */
fun World.home(hero: Hero, quarry: Quarry, stalk: Stalk, now: Moment): Result {
    if (!stalk.over) return Result(hero)
    return change(hero) {
        val before = here.beasts[quarry.id] ?: Sighting()
        when (stalk.end!!) {
            StalkEnd.FLED, StalkEnd.GONE -> practise(Skill.TRACKING, 4)
            else -> {
                here = here.copy(beasts = here.beasts + (quarry.id to Sighting(before.seen + 1, before.clean + if (stalk.shot == Shot.CLEAN) 1 else 0)))
                learn(quarry.word)
                val percent = when (stalk.shot) { Shot.CLEAN -> 100; Shot.FAIR -> 60; Shot.POOR -> 30; else -> 0 }
                quarry.gives.forEach { (item, count) -> (count * percent + 50).div(100).takeIf { it > 0 }?.let { give(item, it) } }
                practise(Skill.TRACKING, if (stalk.end == StalkEnd.WATCHED) 22 else 10 + percent / 10)
                experience((if (before.seen == 0) 25 else 0) + (14 + 2 * quarry.skill) * fading("track", now) / 100)
                deed("track", quarry.id)
            }
        }
    }
}
