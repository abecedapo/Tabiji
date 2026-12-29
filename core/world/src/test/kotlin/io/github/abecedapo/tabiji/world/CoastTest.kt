package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Brewing
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Trait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The coast, the sunken city, the temple and the wilds: side doors, the kettle, the second way below, and names. */
class CoastTest {
    private val content = Content.load()
    private val world = World(content)
    private val noon = Moment(20_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private fun hero(place: String, vararg done: String) = world.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero.let { h ->
        h.copy(place = place, known = h.known + place, done = h.done + done.map(::Done), bag = mapOf("remedy" to 3))
    }

    private fun open(h: Hero, to: String) = world.paths(h).first { it.place.id == to }.open

    @Test
    fun `every region has a main door and two side doors, and those open nothing else`() {
        for ((from, to, story) in listOf(Triple("valley", "harbour", "empty.aya" to "chapter.questions"), Triple("harbour", "causeway", "lantern.harbour" to "chapter.joining"), Triple("slope", "steps", "hill" to "chapter.conditions"), Triple("temple", "ashgate", "fire.ask" to "chapter.giving"))) {
            val path = content.place(from).paths.first { it.to == to }
            assertFalse("$to is closed at first", open(hero(from), to))
            assertEquals("$to has two side doors", 2, path.also.size)
            assertTrue("one of them is a friendship", path.also.any { it.bonds.isNotEmpty() } && path.also.none { it.learned.isNotEmpty() })
            val (step, chapter) = story
            val done = if (step in content.quests) content.quests.getValue(step).steps.map { it.id } else listOf(step)
            assertFalse("the story alone is not enough", open(hero(from, *done.toTypedArray()), to))
            assertTrue(open(hero(from, *done.toTypedArray()).copy(learned = setOf(chapter)), to))
            for (need in path.also) {
                val steps = need.done.flatMap { d -> content.quests[d]?.steps?.map { it.id } ?: listOf(d) }
                val guest = hero(from, *steps.toTypedArray()).copy(bonds = need.bonds)
                assertTrue("$need", open(guest, to))
                assertTrue("nothing was learned by it", guest.learned.isEmpty() && world.studied(guest, emptyList(), false).hero.unlocked.isEmpty())
            }
        }
    }

    // ---- The kettle

    private fun brewer(place: String = "kettle") = hero(place, "fire.sui").let { it.copy(unlocked = setOf("brewing"), bag = it.bag + mapOf("lotus" to 9, "tea.leaf" to 9, "sage" to 9, "moss" to 9, "feather" to 9)) }

    private fun brew(from: Hero, slips: Int = 0, told: Boolean = false, of: String = "draught.clear"): Brewed {
        var h = world.steep(from, of, Random(5)).hero
        assertNotNull(h.brew)
        if (told) h = world.tell(h)
        var last: Brewed? = null
        repeat(Brewing.TURNS) { i ->
            // Closing the game in the middle changes nothing.
            assertEquals(h, Saves.read(Saves.write(h)))
            val right = world.brew(h.brew!!).let { it.right(it.now!!) }
            last = world.ladle(h, if (i < slips) Ladle.entries.first { it != right } else right, noon)
            h = last!!.result.hero
        }
        return last!!
    }

    @Test
    fun `whoever follows the scroll fills good bottles`() {
        val done = brew(brewer())
        assertEquals("draught.clear_master" to 2, done.made to done.count)
        assertNull(done.result.hero.brew)
        assertEquals("the ingredients are gone", 7, done.result.hero.count("lotus"))
        assertTrue(done.result.hero.skills.getValue(Skill.BREWING) > 0 && done.result.hero.xp > brewer().xp)
        assertEquals("draught.clear_fine", brew(brewer(), told = true).made)
        assertEquals("draught.clear", brew(brewer(), slips = 2).made)
        assertEquals("draught.clear_poor", brew(brewer(), slips = 5).made)
        assertEquals("remedies only differ in number", listOf("remedy" to 7, "remedy" to 4), listOf(brew(brewer(), of = "remedy.kettle"), brew(brewer(), slips = 5, of = "remedy.kettle")).map { it.made to it.count })
        assertNull("not without the ingredients", world.steep(brewer().copy(bag = emptyMap()), "draught.clear", Random(1)).hero.brew)
        assertNull("not anywhere", world.steep(brewer("temple"), "draught.clear", Random(1)).hero.brew)
        assertNotNull("but at home, with a corner for it", world.steep(brewer("home").let { it.copy(done = it.done + Done(HOME_STEP), marks = listOf(Done("room.kettle"))) }, "draught.clear", Random(1)).hero.brew)
        assertTrue(world.brews().all { it.at == Station.KETTLE } && world.brews().size == 6)
    }

    @Test
    fun `a draught goes beside a meal and ends with it`() {
        val h = hero("trail").let { it.copy(bag = it.bag + mapOf("draught.stone_fine" to 1, "draught.wind" to 1, "bread" to 1)) }
        val before = world.loadout(h)
        val fed = world.eat(world.drink(h, "draught.stone_fine", noon).hero, "bread", noon).hero
        assertEquals("draught.stone_fine" to "bread", fed.draught to fed.meal)
        assertTrue(world.loadout(fed).defense > before.defense + 14 && Trait.THORNS in world.loadout(fed).traits)
        val other = world.drink(fed, "draught.wind", noon).hero
        assertTrue("one after another, never two", Trait.THORNS !in world.loadout(other).traits && Trait.FIRST in world.loadout(other).traits)
        assertNull("after an hour it is gone", world.digest(fed, Moment(noon.millis + Moment.DAY)).draught)
        assertEquals("draught.stone_fine", world.digest(fed, Moment(noon.millis + Moment.DAY - 5)).draught)
        val foe = content.foes.getValue("boar").second
        assertNull(world.afterFight(fed, foe, "x", Outcome.WON, 0, noon, Random(1)).hero.draught)
        assertEquals("a meal is no draught", h, world.drink(h, "bread", noon).hero)
    }

    // ---- The sunken halls

    @Test
    fun `the halls open like the mine, and both keep their own depth`() {
        val story = content.quests.getValue("lantern").steps.map { it.id }
        fun at(step: String) = hero("forum", *(listOf("start.lantern") + story.takeWhile { it != step }).toTypedArray()).copy(depth = 2)
        assertTrue(world.runs(at("lantern.stones")).isEmpty())
        assertEquals(listOf("flood"), world.runs(at("lantern.flood")))
        val through = world.afterDelve(at("lantern.flood"), "flood", "a", DelveEnd.CLEARED, List(6) { Loot.entries[it % 4] }, 5, 0, noon, Random(4), mapOf("eel" to 1))
        assertTrue("lantern.flood" in through.hero.doneSteps && "denkiunagi" in through.hero.words && through.hero.deepest.isEmpty())
        assertEquals(listOf("throne"), world.runs(at("lantern.throne")).filter { it.startsWith("throne") })
        var h = at("lantern.throne")
        for (d in 0..3) h = world.afterDelve(h, if (d == 0) "throne" else "throne.$d", "k$d", DelveEnd.CLEARED, listOf(Loot.RELIC), 9, 0, Moment(noon.millis + d * Moment.DAY * 2), Random(d)).hero
        assertEquals(mapOf("halls" to 3) to 2, h.deepest to h.depth)
        assertTrue(h.count("ring.tide") == 1 && h.count("crown.regent") == 1 && h.count("amulet.moon") == 0 && h.count("pearl.black") >= 4)
        assertEquals("throne.4", world.runs(h).last())
        assertEquals("the hill does not know about it", listOf("deep", "deep.1", "deep.2", "deep.3"), world.runs(h.copy(place = "minehead", done = h.done + Done("hill.deep"))))
    }

    // ---- Names

    @Test
    fun `a weapon with a name needs the name, and has its rule in every quality`() {
        val named = content.recipes.values.filter { content.item(it.makes).rarity == Rarity.LEGENDARY }
        assertEquals(4, named.size)
        for (r in named) {
            val item = content.item(r.makes)
            val m = r.choose.last()
            val smith = hero("ashgate", "names.homura").let { h -> h.copy(unlocked = setOf("anvil"), bag = (r.needs.keys + m.item).associateWith { 20 }, skills = mapOf(Skill.CRAFTING to Skill.start(10))) }
            assertTrue(world.canBuild(smith))
            assertNull("${r.id} without its name", world.lay(smith, r.id, m, Random(1)).hero.work)
            assertTrue(!r.clue.isNullOrBlank())
            val ready = smith.copy(words = r.need.words.toSet(), done = smith.done + Done("start.names") + listOf("names.star", "names.ask").map(::Done))
            var w = world.lay(ready, r.id, m, Random(1)).hero
            repeat(3) { w = world.work(w, false, noon).result.hero }
            assertTrue("${r.id} counts for the quest", "names.make" in w.doneSteps)
            for (q in Quality.entries) assertNotNull("${r.id} in ${q.title}", content.item(content.made(r.makes, q)).awake)
            assertTrue("nothing else has this rule", content.items.values.none { it.id != item.id && it.trait == item.trait })
            val twin = content.items.values.single { it.id == r.id.substringBefore('.') + ".star" }
            assertTrue(item.bonus.attack > twin.bonus.attack)
        }
        assertEquals("one word for each of them", 4, named.flatMap { it.need.words }.distinct().size)
        for (n in named.flatMap { it.need.words }) assertEquals("$n can still be had later, or is a gift", true, content.beings.values.flatMap { it.talks }.count { t -> t.replies.any { n in it.effects.words } } >= 2)
    }

    @Test
    fun `only somebody who sleeps lets a small one out`() {
        val story = content.quests.getValue("fire").steps.map { it.id }
        val evening = Moment(20_000L * Moment.DAY + Moment.DAY / 2 + 1)
        fun at(done: List<String>) = hero("spring", *(done + "paws.hana").toTypedArray()).copy(unlocked = setOf("pets"))
        assertNull(world.shy(at(story.dropLast(1)), evening))
        assertEquals("tatsu", world.shy(at(story), evening)?.id)
        assertNull("it sleeps late", world.shy(at(story), noon))
    }
}
