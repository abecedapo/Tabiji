package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.LineEnd
import io.github.abecedapo.tabiji.rules.Lock
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stone
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.rules.Trap
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * What an evening with only one activity is worth. Somebody with some practice plays each of them for one game
 * day at a time, and every decision takes as long as it takes a person. No activity may leave the others behind.
 */
class BalanceTest {
    private val content = Content.load()
    private val world = World(content)
    private fun steps(vararg quests: String) = quests.flatMap { q -> listOf(Done("start.$q")) + content.quests.getValue(q).steps.map { Done(it.id) } }

    private val base = world.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.KANA).hero.copy(
        done = steps(*content.quests.keys.toTypedArray()), unlocked = content.unlocks.map { it.id }.toSet(), known = content.places.keys, xp = 6000, depth = 0,
        skills = Skill.entries.associateWith { Skill.start(5) }, learned = content.quests.values.flatMap { q -> q.steps.mapNotNull { it.learned } }.toSet() + setOf("chapter.adjectives", "chapter.places", "chapter.clauses"),
        words = content.words.keys, seen = (content.recipes.keys.map { "made.$it" } + content.dishes.values.flatMap { d -> d.choose.map { "cooked.${it.makes}" } }).toSet(),
        catches = content.fish.keys.associateWith { Catch(9, 999) }, beasts = content.quarries.keys.associateWith { Sighting(9, 9) }, claimed = setOf("book.5", "book.11"),
        bag = mapOf("rod.oak" to 1, "sickle" to 1, "hatchet" to 1, "pick.iron" to 1, "remedy" to 20),
        worn = mapOf(Slot.WEAPON to "sword.iron", Slot.BODY to "vest.scale", Slot.HEAD to "cap.scale", Slot.HANDS to "bracers.hide", Slot.FEET to "boots.hide"),
    )

    /** The same person, two stories later. */
    private val late = base.copy(
        xp = 26_000, skills = Skill.entries.associateWith { Skill.start(9) }, attributes = base.attributes + mapOf(Attribute.STRENGTH to 12, Attribute.DEFENSE to 8, Attribute.WISDOM to 5), claimed = setOf("book.5", "book.11", "book.18"),
        bag = mapOf("rod.sea" to 1, "sickle" to 1, "hatchet" to 1, "pick.star" to 1, "remedy" to 20), deepest = mapOf("halls" to 0), seen = base.seen + content.recipes.keys.map { "brewed.$it" },
        worn = mapOf(Slot.WEAPON to "sword.star", Slot.BODY to "mail.iron", Slot.HEAD to "helm.bronze", Slot.HANDS to "bracers.copper", Slot.FEET to "boots.deer", Slot.SHIELD to "shield.copper", Slot.TRINKET to "ring.jade"),
    )
    private val far = setOf("Salt Coast", "Sunken City", "Cloud Temple", "Ash Wilds")

    /** One thing after another until the hour is over: seconds that passed, and the hero afterwards. */
    private inner class Hour(place: String, val random: Random, bag: Map<String, Int> = emptyMap(), val later: Boolean = false) {
        var h = (if (later) late else base).let { it.copy(place = place, bag = it.bag + bag) }
        fun here(p: Place) = (p.region in far) == later
        val start = h
        var seconds = 0.0
        val now: Moment get() = Moment(20_000 * Moment.DAY + (seconds * 1000).toLong().coerceAtMost(Moment.DAY - 1))
        /** Time in which one can only wait does not count as playing. */
        var idle = 0.0
        fun rest() { val q = Moment.DAY / 4000.0; val next = (Math.floor(seconds / q) + 1) * q; idle += next - seconds; seconds = next + 1 }
        val played get() = seconds - idle
        fun worth(bag: Map<String, Int>) = bag.entries.sumOf { (id, n) -> content.item(id).let { if (it.tradable) (0 until n).sumOf { world.sellPrice(base, id, "mina", it) } else 0 } }

        /** Coins and experience for each minute of playing. */
        fun rates(): Pair<Double, Double> = (h.coins - start.coins + worth(h.bag.mapValues { (i, n) -> maxOf(0, n - (start.bag[i] ?: 0)) }) - worth(start.bag.mapValues { (i, n) -> maxOf(0, n - (h.bag[i] ?: 0)) })) * 60 / played to (h.xp - start.xp) * 60 / played
    }

    private fun fighter(s: FightState): Choice {
        val me = s.fighters[0]
        val i = s.intent
        return when {
            i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
            Choice.POTION in Fight.choicesFor(s, 0) && me.hp <= 34 -> Choice.POTION
            i == Intent.Seal -> Choice.SHIELD
            Choice.COUNTER in Fight.choicesFor(s, 0) -> Choice.COUNTER
            i == Intent.Harden || me.tied || (s.breed.soft < 100 && s.enemy.openRounds == 0) || s.breed.chips > 0 && s.enemy.defense > 40 || s.faded -> Choice.BREAK
            i is Intent.Strike && (s.breed.trips > 0 || s.breed.scatters && s.enemy.openRounds == 0) && s.enemy.hp > 3 -> Choice.GUARD
            else -> Choice.ATTACK
        }
    }

    private val mine = Delve { random, _, reader, hands, _ -> Lock(reader, hands, "", "", List(3) { Stone("cat", "grey", false) }, random.below(3)) }

    private fun play(what: String, h: Hour): Hour {
        val r = h.random
        while (h.seconds < 1800) when (what) {
            "fishing" -> {
                val spot = content.place(h.h.place).spots.random(r).id
                val (after, cast) = world.cast(h.h, spot, (if (h.later) listOf("bait.shrimp", "bait.worm") else listOf("bait.berry", "bait.worm", "bait.glow")).random(r), h.now, r)!!
                var line = cast.hooked()
                h.seconds += 6 + 1.6 * cast.signals.size
                while (!line.over) { line = Angling.answer(line, Angling.best(line)); h.seconds += 2.6 }
                h.h = if (line.end == LineEnd.LANDED) world.landed(after.hero, cast, Landing.KEEP, h.now).hero else after.hero
                h.seconds += 3
            }
            "gathering" -> {
                val places = content.places.values.filter { h.here(it) && it.patches.size >= 3 }
                val place = places.firstOrNull { p -> world.growing(h.h.copy(place = p.id), h.now).size >= 2 } ?: break
                h.h = h.h.copy(place = place.id)
                h.seconds += 8
                var (res, walk) = world.walk(h.h, h.now, r)
                while (!walk.over) {
                    walk = world.approach(walk, walk.offers.first(), r)
                    h.seconds += 5
                    if (walk.rightFirst != null) { h.seconds += 7; world.tell(res.hero, walk, walk.rightFirst!!, h.now, r).let { res = it.result; walk = it.walk } }
                    world.pick(res.hero, walk, world.harvest(res.hero, walk.at!!, h.now).first == 0, h.now, r).let { res = it.result; walk = it.walk }
                    h.seconds += 4
                }
                h.h = res.hero
            }
            "mining" -> {
                val vein = content.place(h.h.place).veins.sortedByDescending { it.skill }.firstOrNull { world.rested(h.h, it.id, h.now) }
                if (vein == null) h.rest() else {
                    var (res, s) = world.dig(h.h, vein.id, h.now, r)!!
                    h.seconds += 8
                    var props = 0
                    while (!s.over) {
                        s = if (s.firm > s.worst - 3) world.stroke(res.hero, s, Stroke.SWING).second else if (props++ < 2 && s.light > 3) world.stroke(res.hero, s, Stroke.PROP).let { res = it.first; it.second } else Digging.leave(s)
                        h.seconds += 3.6
                    }
                    h.h = world.surface(res.hero, s, h.now).hero
                    h.seconds += 4
                }
            }
            "tracking" -> {
                val found = world.follow(h.h, h.now, r)
                if (found == null) h.rest() else {
                    val (res, trail) = found
                    var s = world.approach(res.hero, trail, trail.freshFirst)
                    h.seconds += 14
                    while (!s.over) { s = Tracking.move(s, Tracking.best(s).let { if (it == Move.LOOK) Move.WAIT else it }); h.seconds += 4.5 }
                    h.h = world.home(res.hero, trail.quarry, s, h.now).hero
                    h.seconds += 5
                }
            }
            "cooking" -> {
                val (dish, main) = content.dishes.values.filter { (it.hard >= 5) == h.later }.flatMap { d -> d.choose.map { d to it } }.random(r)
                h.h = h.h.copy(bag = h.h.bag + (dish.needs.keys + main.item).associateWith { (h.h.bag[it] ?: 0) })
                h.h = world.put(h.h, dish.id, main, r).hero
                h.seconds += 12
                while (h.h.pot != null) { h.h = world.cook(h.h, Cooking.best(world.pot(h.h.pot!!)), h.now).result.hero; h.seconds += 5 }
                h.seconds += 4
            }
            "building" -> {
                val station = (if (h.later) listOf(Station.BENCH, Station.FORGE, Station.ANVIL) else listOf(Station.BENCH, Station.FORGE)).random(r)
                h.h = h.h.copy(place = when (station) { Station.BENCH -> "mill"; Station.FORGE -> "forge"; else -> "ashgate" })
                val recipe = content.recipes.values.filter { it.at == station && it.hard in if (h.later) 5..8 else 1..5 }.random(r)
                h.h = world.lay(h.h, recipe.id, recipe.choose.minByOrNull { content.item(it.item).value * it.count }, r).hero
                check(h.h.work != null) { recipe.id }
                h.seconds += 14
                while (h.h.work != null) { h.h = world.work(h.h, false, h.now).result.hero; h.seconds += 4 }
                h.seconds += 4
            }
            "hunting" -> {
                val (place, foe) = content.foes.values.filter { h.here(it.first) }.random(r)
                h.h = h.h.copy(place = place.id, bag = h.h.bag + ("remedy" to 20))
                var f = Fight.start(r.nextLong(), listOf(world.loadout(h.h)), Breed.of(foe.breed))
                h.seconds += 14
                while (!f.over) { val c = fighter(f); f = Fight.resolve(f, mapOf(0 to c)).state; h.seconds += if (c in Choice.JAPANESE) 9 else 5 }
                h.h = world.afterFight(h.h, foe, "f${h.seconds}", f.outcome, 0, h.now, r).hero
                h.seconds += 6
            }
            "the mine" -> {
                h.h = h.h.copy(place = if (h.later) "forum" else "minehead", bag = h.h.bag + ("remedy" to 20))
                val id = if (h.later) Delve.id("throne", minOf(h.h.depthIn(content.cave("throne")) + 1, 1)) else Delve.id("deep", minOf(h.h.depth + 1, 1))
                var s = mine.start(id, r.nextLong(), listOf(world.loadout(h.h)), listOf(emptySet()))
                h.seconds += 15
                while (!s.over) {
                    val me = s.party[0]
                    val move = when {
                        s.fight != null -> fighter(s.fight!!).wire.also { h.seconds += if (it.length == 1) 9 else 5 }
                        s.lock != null -> { h.seconds += 14; "${s.lock!!.right}" }
                        s.doors.isNotEmpty() -> { h.seconds += 6; "0" }
                        s.here!!.chamber == Chamber.TRAP -> { h.seconds += 14; "${Trap.valueOf(s.here!!.what).right}" }
                        s.here!!.chamber == Chamber.HOARD -> { h.seconds += 7; if (me.hp * 2 > me.loadout.health) "1" else "0" }
                        s.here!!.chamber == Chamber.VEIN -> { h.seconds += 5; if (s.digs < 2) "0" else "1" }
                        else -> { h.seconds += 7; "0" }
                    }
                    s = mine.resolve(s, mapOf(0 to move)).state
                }
                h.h = world.afterDelve(h.h, id, "d${h.seconds}", s.end!!, s.loot.map { it.loot }, s.at, 0, h.now, r).hero
                h.seconds += 10
            }
            "brewing" -> {
                val brew = world.brews().random(r)
                h.h = world.steep(h.h, brew.id, r).hero
                // Reading comes first, and then every look into the kettle takes as long as finding the right line.
                h.seconds += 22
                while (h.h.brew != null) { h.h = world.ladle(h.h, world.brew(h.h.brew!!).let { it.right(it.now!!) }, h.now).result.hero; h.seconds += 6 }
                h.seconds += 4
            }
            "orders" -> {
                val order = world.orders(h.now).firstOrNull { !world.filled(h.h, it, h.now) } ?: break
                h.h = h.h.copy(place = "market")
                h.h = world.deliver(h.h, order.id, h.now).hero
                // Getting everything together is the real work, here it is only the way and the talk.
                h.seconds += 25
            }
        }
        return h
    }

    @Test
    fun `no activity leaves the others behind`() {
        compare(false, mapOf("fishing" to "lake", "gathering" to "edge", "mining" to "minehead", "tracking" to "slope", "cooking" to "inn", "building" to "mill", "hunting" to "clearing", "the mine" to "minehead", "orders" to "market"))
        compare(true, mapOf("fishing" to "rocks", "gathering" to "beach", "mining" to "ashfield", "tracking" to "steps", "cooking" to "inn", "building" to "mill", "hunting" to "crater", "the mine" to "forum", "brewing" to "kettle"))
    }

    private fun compare(later: Boolean, places: Map<String, String>) {
        val stock = content.items.values.filter { it.kind == Kind.FIND || it.kind == Kind.MEAL || it.kind == Kind.BAIT || later && it.kind == Kind.FISH && it.parts.isNotEmpty() }.associate { it.id to 400 }
        val rates = places.mapValues { (what, place) ->
            val runs = (1..40).map { n -> play(what, Hour(place, Random(n * 31L), stock, later)) }
            val all = runs.map { it.rates() }
            Triple(all.map { it.first }.average(), all.map { it.second }.average(), runs.map { it.played / 60 }.average())
        }
        rates.forEach { (what, r) -> println("%-10s %5.1f coins and %5.1f experience a minute, %4.1f minutes of half an hour".format(what, r.first, r.second, r.third)) }
        // Coins and experience count the same. Orders only pay more for what the others bring, so they are left out.
        val score = (rates - "orders").mapValues { it.value.first + it.value.second }
        val mean = score.values.average()
        println(score.mapValues { "%.0f %%".format(it.value * 100 / mean) })
        assertTrue("${score.maxBy { it.value }} against $mean", score.values.max() <= mean * 1.25)
        assertTrue("${score.minBy { it.value }} against $mean", score.values.min() >= mean * 0.7)
    }
}
