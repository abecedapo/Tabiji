package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Line
import io.github.abecedapo.tabiji.rules.Signal
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Tackle
import io.github.abecedapo.tabiji.rules.Trait
import kotlin.random.Random

/*
 * Fishing. The world decides which fish takes the bait, the rules in core/rules/Angling decide the
 * rest. A line in the water is not saved: whoever closes the game loses the bait and nothing else.
 */

/** A line in the water. */
data class Cast(val spot: String, val fish: Fish, val size: Int, val seed: Long, val signals: List<Signal>, val tackle: Tackle) {
    val window: Int get() = fish.temper.window(tackle.skill)
}

/** What a landed fish means before one decides what to do with it. */
enum class Landing { KEEP, RELEASE }

/** Rewards for the fish book, by the number of different kinds. */
private val BOOK = mapOf(5 to "charm.hook", 11 to "charm.koi")

const val CRUMBS = "crumbs"

fun World.canFish(hero: Hero): Boolean = content.place(hero.place).spots.isNotEmpty() && can(hero, "fishing") && rod(hero) != null

/** The best rod in the bag. */
fun World.rod(hero: Hero): Item? = hero.bag.keys.mapNotNull(content::find).filter { it.rod > 0 }.maxByOrNull { it.rod }

/** Everything in the bag that works as bait. Crumbs are always there and are not in this list. */
fun World.baits(hero: Hero): List<Item> = hero.bag.keys.mapNotNull(content::find).filter { b -> b.kind == Kind.BAIT || content.fish.values.any { b.id in it.bait } }.sortedBy { it.name }

/** Which fish would take [bait] here and now, and how likely each one is. */
fun World.biting(hero: Hero, spot: String, bait: String, part: DayPart): Map<Fish, Int> {
    val skill = hand(hero, Skill.FISHING)
    val table = content.fish.values.filter { f -> spot in f.spots && (f.time.isEmpty() || part in f.time) && f.skill <= skill }
        .mapNotNull { f -> (if (bait in f.bait) f.weight * 4 else if (f.strength == 1 && bait != CRUMBS) f.weight else 0).takeIf { it > 0 }?.let { f to it } }.toMap()
    // Somebody small is always hungry.
    return table.ifEmpty { mapOf(content.fish.values.minBy { it.strength * 100 + it.size[1] } to 1) }
}

/** Throws the line. The bait is gone, whatever happens. */
fun World.cast(hero: Hero, spot: String, bait: String, now: Moment, random: Random): Pair<Result, Cast>? {
    if (!canFish(hero) || content.spots[spot]?.first?.id != hero.place || (bait != CRUMBS && baits(hero).none { it.id == bait })) return null
    val table = biting(hero, spot, bait, now.part)
    var roll = random.nextInt(table.values.sum())
    val fish = table.entries.first { roll -= it.value; roll < 0 }.key
    // Two throws, so that average sizes are common and records are rare.
    val size = fish.size.let { (a, b) -> a + (random.nextInt(b - a + 1) + random.nextInt(b - a + 1)) / 2 }
    val seed = random.nextLong()
    val rod = rod(hero)!!
    val tackle = Tackle(rod.rod.coerceIn(1, 5), hand(hero, Skill.FISHING) + if (rod.awake == Trait.CALM) 4 else 0)
    return change(hero) { if (bait != CRUMBS) remove(bait, 1) } to Cast(spot, fish, size, seed, Angling.signals(seed, fish.temper), tackle)
}

fun Cast.hooked(): Line = Angling.hooked(seed, fish.temper, tackle)

/** Nothing on the hook. Even that teaches a little. */
fun World.missed(hero: Hero): Result = change(hero) { practise(Skill.FISHING, 2) }

/** The fish is on land. Whoever lets it go learns more from it. */
fun World.landed(hero: Hero, cast: Cast, landing: Landing, now: Moment): Result {
    val fish = cast.fish
    if (landing == Landing.KEEP && hero.count(fish.id) == 0 && space(hero) <= 0) return Result(hero, listOf(News.Said("Your bag is full. Let it go, or make room.")))
    return change(hero) {
        val before = here.catches[fish.id]
        here = here.copy(catches = here.catches + (fish.id to Catch((before?.count ?: 0) + 1, maxOf(before?.best ?: 0, cast.size))))
        if (before == null) {
            news += News.First(fish.id)
            learn(fish.word)
        } else if (cast.size > before.best) news += News.Record(fish.id, cast.size)
        if (landing == Landing.KEEP) give(fish.id, 1)
        practise(Skill.FISHING, 6 + 4 * fish.strength + (if (before == null) 12 else 0) + if (landing == Landing.RELEASE) 4 else 0)
        experience((if (before == null) 10 + 4 * fish.strength else 0) + (10 + 7 * fish.strength) * fading("catch", now) / 100)
        BOOK[here.catches.size]?.takeIf { "book.${here.catches.size}" !in here.claimed }?.let { reward ->
            here = here.copy(claimed = here.claimed + "book.${here.catches.size}")
            news += News.Said("${here.catches.size} kinds in your fish book. Umi has left something for you.")
            give(reward, 1)
        }
        deed("catch", fish.id)
    }
}

/** Turns a fish into what is needed at a bench or a fire. */
fun World.clean(hero: Hero, fish: String): Result {
    val item = content.item(fish)
    if (item.parts.isEmpty() || hero.count(fish) == 0) return Result(hero)
    if (item.parts.keys.count { hero.count(it) == 0 } > space(hero) + if (hero.count(fish) == 1) 1 else 0) return Result(hero, listOf(News.Said("Your bag is full. Sell or give something away first.")))
    return change(hero) {
        remove(fish, 1)
        item.parts.forEach { (part, count) -> give(part, count) }
    }
}

/** What others call somebody with this fish book. */
fun World.anglerTitle(hero: Hero): String? = when (hero.catches.size) {
    0, 1, 2 -> null
    in 3..5 -> "Patient hand"
    in 6 until content.fish.size -> "Angler of Riverside"
    else -> "Friend of the river"
}

/** The strongest fish of this place, once the story has led there. A friend who is further ahead opens it as well. */
fun World.master(hero: Hero): Master? = content.place(hero.place).master?.takeIf { it.step in hero.doneSteps || next(hero, it.step) }

/** [key] works as in [World.afterFight]. A lost line costs nothing. */
fun World.afterMaster(hero: Hero, master: Master, key: String, landed: Boolean, now: Moment): Result {
    val claim = "fight.$key"
    if (claim in hero.claimed) return Result(hero)
    return change(hero) {
        claim(claim)
        practise(Skill.FISHING, if (landed) 30 else 8)
        if (!landed) return@change
        val share = share(master.id, now)
        experience(master.xp * share / 100)
        learn(master.word)
        master.gives.forEach { (item, count) -> (count * share / 100).takeIf { it > 0 }?.let { give(item, it) } }
        if (master.step !in here.doneSteps && content.steps.getValue(master.step).first.id in here.started) finish(master.step, null)
    }
}
