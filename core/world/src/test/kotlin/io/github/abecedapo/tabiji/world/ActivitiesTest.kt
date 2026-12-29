package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Bench
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.LineEnd
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Fishing, gathering, building and hunting, and how they feed each other. */
class ActivitiesTest {
    private val content = Content.load()
    private val world = World(content)
    private fun at(part: DayPart, day: Long = 20_000) = Moment(day * Moment.DAY + part.ordinal * (Moment.DAY / 4) + 1)
    private val noon = at(DayPart.DAY)

    private val kana = setOf("lesson.h1", "lesson.h2", "chapter.hiragana", "chapter.katakana")
    private fun steps(vararg quests: String) = quests.flatMap { q -> listOf(Done("start.$q")) + content.quests.getValue(q).steps.map { Done(it.id) } }

    /** Somebody who has finished the first two stories and every introduction. */
    private fun ready(style: Style = Style.BLADE, place: String = "riverbank", skill: Int = 0) = world.create("Ana", Look(), style, Difficulty.NORMAL, Reading.NEW).hero.copy(
        done = steps("boar", "letters", "herbs", "rod", "hunt") + listOf("start.wheel", "wheel.sota", "wheel.kiku", "wheel.being", "wheel.tools").map { Done(it) },
        learned = kana + "chapter.being", unlocked = setOf("gathering", "fishing", "hunting", "workshop"), place = place, known = content.places.keys,
        bag = mapOf("rod.willow" to 1, "sickle" to 1, "hatchet" to 1), skills = Skill.entries.associateWith { skill }, xp = 2400,
    )

    // ---- Unlocks

    @Test
    fun `new activities open one after the other, and each has its own quest`() {
        val start = world.create("Ana", Look(), Style.BOW, Difficulty.NORMAL, Reading.NEW).hero
        val learned = world.studied(start, listOf("lesson.h1", "lesson.h2"), fresh = true)
        assertTrue("the road comes first", learned.hero.unlocked.isEmpty())
        val done = start.copy(done = steps("boar"), learned = kana - "chapter.katakana")
        val first = world.wake(done)
        assertEquals(listOf(News.Unlocked("gathering"), News.Started("herbs", null)), first.news)
        assertFalse("nobody has shown how", world.can(first.hero, "gathering"))
        val shown = first.hero.copy(done = first.hero.done + Done("herbs.nao"))
        assertTrue(world.can(shown, "gathering"))
        assertFalse("one thing at a time", "fishing" in world.wake(shown).hero.unlocked)
        val second = world.wake(first.hero.copy(done = first.hero.done + steps("herbs").drop(1)))
        assertEquals(setOf("gathering", "fishing"), second.hero.unlocked)
        assertTrue("waking up twice changes nothing", world.wake(second.hero).news.isEmpty())
    }

    @Test
    fun `a hero from the last version finds everything new`() {
        val old = world.create("Ana", Look(), Style.STAFF, Difficulty.NORMAL, Reading.NEW).hero.copy(done = steps("boar", "letters"), learned = kana)
        val now = world.wake(old).hero
        assertEquals(setOf("gathering"), now.unlocked)
        val sota = world.begin(now.copy(place = "market"), "sota", noon)!!
        assertEquals("the story goes on", "sota.mill", sota.talk.takeIf { it != "sota.first" } ?: world.begin(now.copy(place = "market", done = now.done + steps("pie")), "sota", noon)!!.talk)
    }

    // ---- Fishing

    @Test
    fun `every fish can be caught by somebody who reads the fish book`() {
        for (fish in content.fish.values) {
            val spot = content.spots.getValue(fish.spots.first())
            val part = fish.time.firstOrNull() ?: DayPart.DAY
            val hero = ready(place = spot.first.id, skill = Skill.start(fish.skill)).let { h -> if (fish.bait.first() == CRUMBS) h else h.copy(bag = h.bag + (fish.bait.first() to 5)) }
            assertTrue(fish.id, fish in world.biting(hero, spot.second.id, fish.bait.first(), part))
            if (fish.skill > 1) assertFalse("${fish.id} waits for experience", fish in world.biting(hero.copy(skills = emptyMap()), spot.second.id, fish.bait.first(), part))
            fish.time.takeIf { it.isNotEmpty() }?.let { t -> DayPart.entries.first { it !in t }.let { assertFalse(fish in world.biting(hero, spot.second.id, fish.bait.first(), it)) } }
        }
        for (spot in content.spots.keys) for (part in DayPart.entries) assertTrue(world.biting(ready(), spot, CRUMBS, part).isNotEmpty())
    }

    @Test
    fun `a cast costs one bait, and a fish is counted once`() {
        val hero = ready().let { it.copy(bag = it.bag + ("bait.worm" to 2)) }
        assertNull("not from here", world.cast(hero, "jetty", CRUMBS, noon, Random(1)))
        assertNull("no such bait", world.cast(hero, "stones", "bait.glow", noon, Random(1)))
        assertNull("no rod", world.cast(hero.copy(bag = mapOf("bait.worm" to 1)), "stones", "bait.worm", noon, Random(1)))
        val (after, cast) = world.cast(hero, "stones", "bait.worm", noon, Random(4))!!
        assertEquals(1, after.hero.count("bait.worm"))
        val first = world.landed(after.hero, cast, Landing.KEEP, noon)
        assertEquals(1, first.hero.count(cast.fish.id))
        assertTrue(News.First(cast.fish.id) in first.news && News.Learned(cast.fish.word) in first.news)
        val again = world.landed(first.hero, cast.copy(size = cast.size + 1), Landing.RELEASE, noon)
        assertEquals("let go", 1, again.hero.count(cast.fish.id))
        assertEquals(Catch(2, cast.size + 1), again.hero.catches[cast.fish.id])
        assertTrue(News.Record(cast.fish.id, cast.size + 1) in again.news && News.First(cast.fish.id) !in again.news)
        val full = after.hero.copy(bag = content.items.values.filter { it.kind != Kind.QUEST && it.kind != Kind.FISH }.map { it.id }.take(World.SPACE).associateWith { 1 })
        assertEquals("a full bag loses nothing", full, world.landed(full, cast, Landing.KEEP, noon).hero)
    }

    @Test
    fun `the fish book rewards collecting`() {
        var h = ready()
        content.fish.values.forEach { f -> h = world.landed(h, world.cast(ready(), "stones", CRUMBS, noon, Random(1))!!.second.copy(fish = f), Landing.KEEP, noon).hero }
        assertEquals(1, h.count("charm.hook"))
        assertEquals(1, h.count("charm.koi"))
        assertEquals("Friend of the river", world.anglerTitle(h))
    }

    // ---- Gathering

    @Test
    fun `whoever leaves enough gathers more in the end`() {
        fun week(all: Boolean): Int {
            var h = ready(place = "edge")
            for (day in 0L until 12) {
                val now = at(DayPart.DAY, 20_000 + day)
                if (world.growth(h, "edge.sage", now) < (if (all) 1 else 3)) continue
                h = world.pick(h, Walk("edge", 1, listOf("edge.sage"), at = "edge.sage"), all, now, Random(1000)).result.hero
            }
            return h.count("sage")
        }
        println("sage in twelve days: ${week(all = false)} with care, ${week(all = true)} without")
        assertTrue(week(all = false) >= week(all = true) + 3)
    }

    @Test
    fun `plants that look alike cost a stop and teach something`() {
        val h = ready(place = "edge")
        val walk = world.approach(Walk("edge", 1, listOf("edge.yomogi", "edge.sage")), "edge.yomogi", Random(3))
        assertNotNull(walk.rightFirst)
        assertEquals("nothing is picked before the choice", h, world.pick(h, walk, false, noon, Random(1)).result.hero)
        val wrong = world.tell(h, walk, !walk.rightFirst!!, noon, Random(1))
        assertEquals(2, wrong.walk.stop)
        assertTrue(wrong.walk.told!!.isNotBlank() && "edge.yomogi" !in wrong.walk.offers && wrong.result.hero.bag == h.bag)
        val right = world.tell(h, walk, walk.rightFirst!!, noon, Random(1))
        val picked = world.pick(right.result.hero, right.walk, false, noon, Random(1000))
        assertTrue(picked.result.hero.count("yomogi") >= 2)
    }

    @Test
    fun `a walk ends after three stops, and tools open new patches`() {
        repeat(200) { n ->
            val random = Random(n)
            val place = content.places.values.filter { it.patches.isNotEmpty() }.random(random)
            val h = ready(place = place.id).let { if (n % 2 == 0) it.copy(bag = it.bag - "sickle" - "hatchet") else it }
            val now = at(DayPart.entries[n % 4])
            if (n % 2 == 0) assertTrue(world.growing(h, now).none { it.tool != null })
            var (r, walk) = world.walk(h, now, random)
            var stops = 0
            while (!walk.over) {
                assertTrue(walk.offers.size in 1..3)
                walk = world.approach(walk, walk.offers.first(), random)
                if (walk.rightFirst != null) world.tell(r.hero, walk, walk.rightFirst!!, now, random).let { r = it.result; walk = it.walk }
                world.pick(r.hero, walk, random.nextBoolean(), now, random).let { r = it.result; walk = it.walk }
                stops++
            }
            assertTrue(stops in 1..3 && r.hero.bag.values.sum() > h.bag.values.sum())
        }
    }

    // ---- The workbench

    @Test
    fun `work uses up its material and survives a closed game`() {
        val recipe = content.recipes.getValue("vest.scale")
        val silk = recipe.choose.last()
        val h = ready(place = "mill").let { it.copy(bag = it.bag + mapOf("scales" to 9, "silk" to 2)) }
        assertFalse("not without scales", world.enough(h.copy(bag = mapOf("silk" to 2)), recipe, silk))
        val laid = world.lay(h, "vest.scale", silk, Random(5)).hero
        assertEquals(1, laid.count("scales"))
        assertEquals(0, laid.count("silk"))
        assertEquals("one thing at a time", laid, world.lay(laid.copy(), "vest.scale", silk, Random(6)).hero)
        fun finish(from: Hero, vararg bold: Boolean) = bold.fold(Worked(Result(from), null)) { w, b -> world.work(w.result.hero, b, noon) }
        val a = finish(laid, true, true, true)
        assertEquals("loading does not change the luck", a, finish(Saves.read(Saves.write(laid))!!, true, true, true))
        assertNull(a.result.hero.work)
        assertEquals("vest.scale", finish(laid, false, false, false).made)
        assertEquals(Quality.NORMAL, world.outcome(laid.work!!, Bench.STAGES))
    }

    @Test
    fun `everything can be built, worn and sold in every quality`() {
        for (r in content.recipes.values.filter { it.at != Station.KETTLE }) for (m in r.choose.ifEmpty { listOf(null) }) {
            var h = ready(place = when (r.at) { Station.FORGE -> "forge"; Station.ANVIL -> "ashgate"; else -> "mill" }, skill = Skill.start(9)).let { x -> x.copy(unlocked = x.unlocked + "mining" + "anvil", done = x.done + Done("hill.tools") + Done("names.homura"), words = r.need.words.toSet()) }.let { it.copy(bag = it.bag + r.needs.mapValues { 12 } + (m?.let { mapOf(it.item to 12) } ?: emptyMap())) }
            h = world.lay(h, r.id, m, Random(3)).hero
            assertNotNull("${r.id} cannot be started", h.work)
            repeat(2) { h = world.work(h, false, noon).result.hero }
            val done = world.work(h, false, noon)
            val item = content.item(done.made!!)
            assertTrue("${r.id} with ${m?.item} is ${item.quality}", (item.quality ?: Quality.NORMAL) <= (m?.best ?: Quality.MASTER))
            assertTrue(done.count >= 1 && done.result.hero.count(item.id) >= done.count)
            if (item.slot != null) assertEquals(item.id, world.wear(done.result.hero, item.id).hero.worn[item.slot])
        }
        val poor = content.item(content.made("vest.scale", Quality.POOR))
        val best = content.item(content.made("vest.scale", Quality.MASTER))
        assertTrue(poor.bonus.defense < 9 && best.bonus.defense > 11 && poor.value < best.value)
        assertEquals("Master scale vest", best.name)
        assertEquals(listOf(2, 3, 4, 5), Quality.entries.map { content.item(content.made("rod.oak", it)).rod })
        assertNull(content.find("vest.scale_golden"))
    }

    // ---- The loop

    private fun clever(s: io.github.abecedapo.tabiji.rules.FightState): Choice {
        val me = s.fighters[0]
        val i = s.intent
        return when {
            i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
            Choice.POTION in Fight.choicesFor(s, 0) && me.hp <= 28 -> Choice.POTION
            i == Intent.Harden || me.tied || (s.breed.soft < 100 && s.enemy.openRounds == 0) -> Choice.BREAK
            i is Intent.Strike && s.breed.trips > 0 && s.enemy.hp > 3 -> Choice.GUARD
            else -> Choice.ATTACK
        }
    }

    private fun rate(l: Loadout, breed: Breed) = (1..1500).count {
        var s = Fight.start(it * 7919L, listOf(l), breed)
        while (!s.over) s = Fight.resolve(s, mapOf(0 to clever(s))).state
        s.outcome == Outcome.WON
    } / 15

    @Test
    fun `fish and plants become gear, and gear wins fights`() {
        val weapons = mapOf(Style.BLADE to ("sword.militia" to "sword.boarstone"), Style.BOW to ("bow.yew" to "bow.boarstone"), Style.STAFF to ("staff.shod" to "staff.boarstone"), Style.WANDERER to ("knife.wakizashi" to "knife.boarstone"))
        for (style in Style.entries) {
            val base = ready(style).let { it.copy(bag = it.bag + ("remedy" to 4)) }
            fun wearing(vararg items: String) = items.fold(base.copy(bag = base.bag + items.associateWith { 1 })) { h, i -> world.wear(h, i).hero }
            val worn = wearing("boots.trail")
            val bought = wearing(weapons.getValue(style).first, "jerkin.leather", "hood.green", "gloves.work", "boots.trail")
            val made = wearing(weapons.getValue(style).second, "vest.scale", "cap.scale", "bracers.hide", "boots.hide")
            for (breed in listOf(Breed.WOLF, Breed.SPIDER, Breed.SLIME, Breed.SALAMANDER)) {
                val (a, b, c) = listOf(worn, bought, made).map { rate(world.loadout(it), breed) }
                println("$style against ${breed.id}: worn things $a%, from the shop $b%, own work $c%")
                assertTrue("$style ${breed.id}: tactics alone can win, $a%", a >= 8)
                assertTrue("$style ${breed.id}: own work is fair, $c%", c >= 80)
                assertTrue("$style ${breed.id}: gear decides, $a% and $c%", c - a >= 20)
            }
        }
    }

    @Test
    fun `a player who only lives from the river and the forest gets everything together`() {
        val wanted = mapOf("scales" to 13, "fibre" to 9, "branch.oak" to 6, "resin" to 5)
        val days = (1..20).map { n ->
            val random = Random(n)
            var h = ready(place = "lake").let { it.copy(bag = it.bag + mapOf("bait.berry" to 40, "bait.worm" to 40)) }
            var day = 0L
            while (wanted.any { (i, c) -> h.count(i) < c }) {
                assertTrue("still nothing after 60 days: ${wanted.keys.associateWith { h.count(it) }}", day++ < 60)
                for (place in listOf("lake", "pond", "island", "trail")) {
                    h = h.copy(place = place)
                    val now = at(DayPart.DAY, 20_000 + day)
                    var (r, walk) = world.walk(h, now, random)
                    while (!walk.over) {
                        walk = world.approach(walk, walk.offers.first(), random)
                        if (walk.rightFirst != null) world.tell(r.hero, walk, walk.rightFirst!!, now, random).let { r = it.result; walk = it.walk }
                        if (walk.at != null) world.pick(r.hero, walk, world.harvest(r.hero, walk.at!!, now).first == 0, now, random).let { r = it.result; walk = it.walk }
                    }
                    h = r.hero
                    if (world.canFish(h)) repeat(2) {
                        val (c, cast) = world.cast(h, content.place(place).spots.last().id, if (h.count("bait.berry") > 0) "bait.berry" else CRUMBS, now, random)!!
                        var line = cast.hooked()
                        while (!line.over) line = Angling.answer(line, Angling.best(line))
                        h = if (line.end == LineEnd.LANDED) world.landed(c.hero, cast, Landing.KEEP, now).hero else c.hero
                        if (content.item(cast.fish.id).parts.isNotEmpty() && h.count(cast.fish.id) > 0) h = world.clean(h, cast.fish.id).hero
                    }
                }
            }
            day
        }
        println("game days for a full set of river gear: ${days.min()} to ${days.max()}, on average ${days.average()}")
        assertTrue(days.average() in 2.0..12.0)
    }
}
