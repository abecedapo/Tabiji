package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.DigEnd
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Shot
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.StalkEnd
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.rules.Trait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Mining, the old mine, cooking, tracking, orders and traits, seen from the hero. */
class DepthsTest {
    private val content = Content.load()
    private val world = World(content)
    private val noon = Moment(20_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private fun later(minutes: Int) = Moment(noon.millis + minutes * 60_000L)
    private fun steps(vararg quests: String) = quests.flatMap { q -> listOf(Done("start.$q")) + content.quests.getValue(q).steps.map { Done(it.id) } }

    private fun ready(place: String, vararg bag: Pair<String, Int>, style: Style = Style.BLADE) = world.create("Ana", Look(), style, Difficulty.NORMAL, Reading.NEW).hero.copy(
        done = steps(*content.quests.keys.toTypedArray()), unlocked = content.unlocks.map { it.id }.toSet(), place = place, known = content.places.keys, bag = mapOf("pick.old" to 1) + bag, xp = 3000,
    )

    @Test
    fun `a shaft uses the vein, wood holds the ceiling, and everything comes up`() {
        val h = ready("minehead", WOOD to 2)
        assertNull("not from here", world.dig(h.copy(place = "slope"), "red", noon, Random(1)))
        assertNull("no pick", world.dig(h.copy(bag = emptyMap()), "red", noon, Random(1)))
        assertNull("too hard for a beginner", world.dig(h, "deep", noon, Random(1)))
        val (r, shaft) = world.dig(h, "red", noon, Random(3))!!
        assertFalse(world.rested(r.hero, "red", noon))
        assertNull(world.dig(r.hero, "red", noon, Random(1)))
        assertTrue("it rests for a quarter of an hour", world.rested(r.hero, "red", later(16)))
        val swung = world.stroke(r.hero, shaft, Stroke.SWING)
        val (propped, held) = world.stroke(swung.first.hero, swung.second, Stroke.PROP)
        assertEquals(1, propped.hero.count(WOOD))
        assertTrue(held.firm > swung.second.firm)
        val bare = propped.hero.copy(bag = propped.hero.bag - WOOD)
        assertEquals("no wood, no prop", held, world.stroke(bare, held, Stroke.PROP).second)
        assertEquals("nothing is paid before the end", bare, world.surface(bare, held, noon).hero)
        val out = world.surface(bare, held.copy(found = listOf("ore.copper", "ore.copper", "salt"), end = DigEnd.OUT), noon).hero
        assertEquals(2, out.count("ore.copper"))
        assertTrue(out.skills.getValue(Skill.MINING) > 0)
        val iron = h.copy(bag = h.bag + ("pick.iron_master" to 1))
        assertTrue("a better pick saves light", world.dig(iron, "red", noon, Random(3))!!.second.light > Digging.LIGHT)
        assertTrue("salted chestnuts as well", world.dig(world.eat(h.copy(bag = h.bag + ("kuri.salt" to 1)), "kuri.salt", noon).hero, "red", noon, Random(3))!!.second.light > Digging.LIGHT)
    }

    @Test
    fun `a meal lasts for an hour and not longer than a fight`() {
        val h = ready("inn", "stew.fish" to 2)
        val fed = world.eat(h, "stew.fish", noon).hero
        assertEquals(world.loadout(h).health + 26, world.loadout(fed).health)
        assertEquals(fed, world.digest(fed, later(59)))
        assertNull(world.digest(fed, later(61)).meal)
        assertNull(world.afterFight(fed.copy(place = "trail"), content.enemies.getValue("wolf"), "x", Outcome.LOST, 0, noon, Random(1)).hero.meal)
        assertNotNull("a meal from an old save waits for the next fight", world.digest(h.copy(meal = "bread"), later(500)).meal)
        val better = content.item("stew.fish_master").bonus.health
        assertTrue("a better cook, a better meal", better > 26)
    }

    @Test
    fun `every dish can be cooked, and the pot survives a closed game`() {
        for (dish in content.dishes.values) for (main in dish.choose) {
            val h = ready("inn").let { it.copy(bag = dish.needs.mapValues { 5 } + (main.item to 5), skills = mapOf(Skill.COOKING to Skill.start(8))) }
            assertTrue(world.enough(h, dish, main))
            assertFalse(world.enough(h.copy(bag = h.bag - main.item), dish, main))
            var c = world.put(h, dish.id, main, Random(5)).hero
            assertNotNull(c.pot)
            assertEquals("one pot at a time", c, world.put(c, dish.id, main, Random(6)).hero)
            c = Saves.read(Saves.write(world.cook(c, Cooking.best(world.pot(c.pot!!)), noon).result.hero))!!
            var made: String? = null
            while (c.pot != null) world.cook(c, Cooking.best(world.pot(c.pot!!)), noon).let { c = it.result.hero; made = it.made }
            assertEquals("${dish.id} with ${main.item}", main.makes, made!!.substringBefore('_'))
            assertEquals(dish.count, c.count(made!!))
        }
        fun mean(pick: (io.github.abecedapo.tabiji.rules.Pot) -> Fire) = (1..300).map { n ->
            var c = world.put(ready("inn", "leek" to 1, "salt" to 1, "meat" to 2), "stew", content.dishes.getValue("stew").choose[0], Random(n)).hero
            var q = Quality.POOR
            while (c.pot != null) world.cook(c, pick(world.pot(c.pot!!)), noon).let { c = it.result.hero; it.made?.let { m -> q = content.item(m).quality ?: Quality.NORMAL } }
            q.ordinal
        }.average()
        val good = mean(Cooking::best)
        println("stew by a beginner who thinks ahead: $good, by one who does nothing: ${mean { Fire.SAME }}")
        assertTrue(good > mean { Fire.SAME } + 0.8)
    }

    @Test
    fun `a hunt begins with the right sign and ends with a choice`() {
        val h = ready("slope")
        assertEquals(2, world.trailsLeft(h, noon))
        val (r, trail) = world.follow(h, noon, Random(2))!!
        assertEquals(1, world.trailsLeft(r.hero, noon))
        val second = world.follow(r.hero, noon, Random(2))!!.first.hero
        assertNull("the forest wants quiet", world.follow(second, noon, Random(2)))
        assertEquals(2, world.trailsLeft(second, later(16)))
        val right = world.approach(r.hero, trail, trail.freshFirst)
        assertEquals(3, right.light - world.approach(r.hero, trail, !trail.freshFirst).light)
        val near = right.copy(distance = 1, alert = 0)
        val shot = world.home(r.hero, trail.quarry, Tracking.move(near, Move.SHOOT), noon).hero
        assertEquals(Shot.CLEAN, near.chance)
        trail.quarry.gives.forEach { (item, n) -> assertEquals(n, shot.count(item)) }
        val seen = world.home(r.hero, trail.quarry, Tracking.move(near, Move.LOOK).also { assertEquals(StalkEnd.WATCHED, it.end) }, noon).hero
        assertEquals(Sighting(1, 0), seen.beasts[trail.quarry.id])
        assertEquals(r.hero.bag, seen.bag)
        assertTrue("whoever looks learns more", seen.skills.getValue(Skill.TRACKING) > shot.skills.getValue(Skill.TRACKING))
        val bow = ready("slope", style = Style.BOW)
        assertTrue("a bow reaches further", world.approach(bow, trail, true).aim > world.approach(h, trail, true).aim)
        val quiet = world.wear(h.copy(bag = h.bag + ("boots.deer_fine" to 1)), "boots.deer_fine").hero
        assertTrue(world.approach(quiet, trail, true).quiet > world.approach(h, trail, true).quiet)
        assertTrue("a beginner meets no serow", world.about(h, DayPart.EVENING).none { it.id == "serow" } && world.about(h.copy(skills = mapOf(Skill.TRACKING to Skill.start(5))), DayPart.EVENING).any { it.id == "serow" })
    }

    @Test
    fun `three orders a day, the same for everybody, and each is paid once`() {
        repeat(200) { n -> world.orders(Moment(n * Moment.DAY)).let { o -> assertEquals(ORDERS, o.map { it.by }.distinct().size); assertEquals(o, world.orders(Moment(n * Moment.DAY + 5))) } }
        val order = world.orders(noon).first()
        val h = ready("market")
        assertEquals("nothing to give", h, world.deliver(h, order.id, noon).hero)
        val rich = h.copy(bag = mapOf(order.item to order.count - 1, content.made(order.item, Quality.FINE) to 3, content.made(order.item, Quality.POOR) to 9).filterValues { it > 0 })
        val paid = world.deliver(rich, order.id, noon).hero
        assertEquals(h.coins + world.pay(order), paid.coins)
        assertEquals("only what was asked for, and nothing spoiled", listOf(0, 2, 9), listOf(order.item, content.made(order.item, Quality.FINE), content.made(order.item, Quality.POOR)).map(paid::count))
        assertEquals(paid, world.deliver(paid, order.id, noon).hero)
        content.orders.forEach { assertTrue("${it.id} pays better than the stall", world.pay(it) > world.sellPrice(h, it.item, "mina") * it.count) }
    }

    @Test
    fun `the old mine opens step by step and pays once`() {
        val before = ready("minehead").let { h -> h.copy(done = h.done.filter { it.step !in listOf("hill.gallery", "hill.verbs", "hill.door", "hill.deep", "hill.word", "hill.choice", "hill.end") && !it.step.startsWith("below") && it.step != "start.below" }) }
        assertEquals(listOf("gallery"), world.runs(before))
        val through = world.afterDelve(before, "gallery", "a", DelveEnd.CLEARED, listOf(Loot.ORE, Loot.CHEST), 5, 1, noon, Random(1), mapOf("bats" to 1, "crab" to 0)).hero
        assertEquals("the book knows whoever was met below", 1, through.foes["bats"])
        assertEquals(0, through.foes["crab"])
        assertTrue("koumori" in through.words)
        assertTrue("hill.gallery" in through.doneSteps && through.coins > before.coins)
        assertEquals(through, world.afterDelve(through, "gallery", "a", DelveEnd.CLEARED, listOf(Loot.ORE), 5, 0, noon, Random(1)).hero)
        assertEquals("first the door has to be read", listOf("gallery"), world.runs(through))
        var h = ready("minehead")
        assertEquals(listOf("deep"), world.runs(h))
        for (d in 0..Delve.DEEPEST) {
            assertTrue(world.runs(h).last() == Delve.id("deep", d))
            h = world.afterDelve(h, Delve.id("deep", d), "d$d", DelveEnd.CLEARED, listOf(Loot.RELIC), 8, 0, later(60 * d), Random(1)).hero
            assertEquals(d, h.depth)
        }
        assertEquals("three trophies", 3, world.content.cave("deep").trophies.values.count { h.count(it) == 1 })
        assertTrue(h.count("clay") >= 10)
        val left = world.afterDelve(ready("minehead"), "deep", "x", DelveEnd.LEFT, listOf(Loot.GEM, Loot.ORE), 3, 0, noon, Random(1)).hero
        assertTrue("whoever turns back keeps it, but nothing opens", left.depth == -1 && left.bag.values.sum() == 3)
    }

    @Test
    fun `traits wake in fine quality, and iron is worth the way`() {
        val h = ready("forge", "sword.iron" to 1, "sword.iron_fine" to 1, "whistle.clay" to 1)
        assertTrue(world.traits(world.wear(h, "sword.iron").hero).isEmpty())
        assertEquals(setOf(Trait.SHAKER), world.loadout(world.wear(h, "sword.iron_fine").hero).traits)
        assertEquals("what was found always shows it", setOf(Trait.SECOND), world.traits(world.wear(h, "whistle.clay").hero))
        assertEquals(Choice.JAPANESE.toSet(), world.loadout(h).skills)
        assertTrue("nobody has shown how", world.loadout(h.copy(unlocked = h.unlocked - "skill.spell")).skills.none { it == Choice.SPELL })
        fun wearing(vararg items: String) = items.fold(h.copy(bag = items.associateWith { 1 } + ("remedy" to 3), unlocked = emptySet())) { x, i -> world.wear(x, i).hero }
        fun rate(hero: Hero) = (1..1200).count { n ->
            var s = Fight.start(n * 7919L, listOf(world.loadout(hero)), Breed.GUARDIAN)
            while (!s.over) s = Fight.resolve(s, mapOf(0 to s.let { f ->
                val i = f.intent
                when {
                    i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
                    Choice.POTION in Fight.choicesFor(f, 0) && f.fighters[0].hp <= 40 -> Choice.POTION
                    i == Intent.Seal -> Choice.SHIELD
                    else -> Choice.ATTACK
                }
            })).state
            s.outcome == Outcome.WON
        } / 12
        val old = rate(wearing("sword.boarstone", "vest.scale", "cap.scale", "bracers.hide", "boots.hide"))
        val iron = rate(wearing("sword.iron_fine", "shield.copper", "mail.iron_fine", "helm.copper", "bracers.copper", "boots.deer", "ring.garnet_fine"))
        println("against the guardian without any words: gear from the bench $old%, gear from the forge $iron%")
        assertTrue(old in 25..90 && iron >= 90 && iron > old)
    }
}
