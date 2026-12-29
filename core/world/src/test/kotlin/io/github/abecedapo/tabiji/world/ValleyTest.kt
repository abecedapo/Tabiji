package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Mood
import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Role
import io.github.abecedapo.tabiji.rules.Taming
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The house, its garden, the museum, animals, trade between regions, festivals and what happens on the road. */
class ValleyTest {
    private val content = Content.load()
    private val world = World(content)
    private val noon = Moment(20_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private fun later(hours: Int) = Moment(noon.millis + hours * 3_600_000L)
    private fun on(month: Int, day: Int) = Moment(LocalDate.of(2027, month, day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())

    /** Everything up to this step of the fifth story is done. */
    private fun hero(until: String = "empty.questions", place: String = "home", name: String = "Ana"): Hero {
        val h = world.create(name, Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
        val before = listOf("boar", "letters", "wheel", "hill").flatMap { q -> listOf(Done(Hero.START + q)) + content.quests.getValue(q).steps.map { Done(it.id) } }
        val own = content.quests.getValue("empty").steps.takeWhile { it.id != until }
        return h.copy(place = place, known = content.places.keys, coins = 5000, done = before + Done(Hero.START + "empty") + own.map { Done(it.id) },
            learned = setOf("chapter.clauses", "chapter.polite"), bag = mapOf("branch.oak" to 60, "bamboo" to 60, "fibre" to 60, "coal" to 9, "resin" to 9, "paper" to 9, "crystal" to 3, "ore.copper" to 9, "cucumber" to 5, "rice" to 5))
    }

    private fun Hero.with(vararg rooms: String) = rooms.fold(this) { h, r -> world.add(h, r).hero.also { assertTrue(r, r in world.rooms(it)) } }

    @Test
    fun `there is always a way into the valley`() {
        val h = hero("empty.setsu", "market").copy(learned = emptySet())
        fun open(x: Hero) = world.paths(x).first { it.place.id == "valley" }.open
        assertFalse(open(h))
        assertTrue("with the language", open(h.copy(learned = setOf("chapter.clauses"))))
        assertTrue("with a good word from Mina", open(h.copy(bonds = mapOf("mina" to 45))))
        assertTrue("with a repaired wheel", open(h.copy(done = h.done + Done("ride.wheel"))))
        assertTrue("and it does not close behind the hero", "valley" in world.reachable(h.copy(bonds = mapOf("mina" to 45))))
    }

    @Test
    fun `whoever had finished everything finds the new story`() {
        val old = hero("empty.jun").let { h -> h.copy(done = h.done.filter { it.step != Hero.START + "empty" }) }
        assertFalse("empty" in old.started)
        val woken = world.wake(old)
        assertTrue("empty" in woken.hero.started)
        assertTrue(News.Started("empty", null) in woken.news)
        assertEquals("jun.market.first", world.begin(woken.hero, "jun.market", noon)!!.talk)
    }

    @Test
    fun `rooms are built once and in order`() {
        val h = hero()
        assertFalse("the bath needs a hearth", world.plans(h).any { it.id == "bath" })
        val warm = h.with("hearth")
        assertEquals(h.coins - content.rooms.getValue("hearth").coins, warm.coins)
        assertEquals("only once", warm, world.add(warm, "hearth").hero)
        assertTrue(world.plans(warm).any { it.id == "bath" })
        assertEquals("not from the street", 0, world.rooms(world.add(h.copy(place = "street"), "garden").hero).size)
        assertEquals("not in a house that belongs to nobody yet", 0, world.rooms(world.add(hero("empty.key"), "garden").hero).size)
        assertTrue("a hearth is a kitchen", world.canCook(warm.copy(unlocked = setOf("cooking"), done = warm.done + Done("soup.fumi"))))
        assertFalse(world.canCook(h.copy(unlocked = setOf("cooking"), done = h.done + Done("soup.fumi"))))
    }

    @Test
    fun `the garden grows in real hours and gives back more than it takes`() {
        var h = hero().with("garden")
        h = world.plant(h, 0, "cucumber", noon).hero
        assertEquals(4, h.count("cucumber"))
        assertEquals("the bed is taken", h, world.plant(h, 0, "rice", noon).hero)
        assertEquals("too early", h, world.harvest(h, 0, later(6)).hero)
        val r = world.harvest(h, 0, later(8))
        assertEquals(4 + content.crops.getValue("cucumber").gives, r.hero.count("cucumber"))
        assertEquals("nothing is left", r.hero, world.harvest(r.hero, 0, later(9)).hero)
        assertNotNull(world.beds(world.plant(r.hero, 0, "rice", later(9)).hero)[0])
        assertEquals("one mark for each bed", 1, world.plant(r.hero, 0, "rice", later(9)).hero.marks.count { it.step.startsWith("plant.0") })
    }

    @Test
    fun `two friends share a house, a garden and a museum`() {
        val a = hero().with("garden", "shelf").let { it.copy(marks = it.marks + Done("gave.coal")) }
        val b = hero(name = "Bor")
        val pa = world.pair(a, "duo", "Bor")
        assertEquals("what was there before goes to the friend", listOf("room.garden", "room.shelf", "gave.coal"), world.report(pa).steps)
        fun tell(from: Hero, to: Hero, now: Moment): Pair<Hero, Hero> {
            val r = world.report(from)
            val seq = to.friend!!.cursor + 1
            val sent = world.absorb(from, r, Letter("duo", world.card(to)), now).hero
            return sent to world.absorb(to, world.report(to), Letter("duo", world.card(from), r.steps.mapIndexed { i, s -> SharedStep(seq + i, s, mine = false) }), now).hero
        }
        var (ha, hb) = tell(pa, world.pair(b, "duo", "Ana"), noon)
        assertEquals(setOf("garden", "shelf"), world.rooms(hb))
        assertEquals(setOf("coal"), world.given(hb))
        assertTrue("nothing is reported twice", world.report(ha).steps.isEmpty() && world.report(hb).steps.isEmpty())
        // One plants, both harvest.
        ha = world.plant(ha, 2, "cucumber", noon).hero
        tell(ha, hb, noon).let { ha = it.first; hb = it.second }
        assertEquals("Ana", world.beds(hb)[2]!!.by)
        val mine = world.harvest(ha, 2, later(8)).hero
        // Ana plants again before Bor was there. His share waits in a basket.
        val again = world.plant(mine, 2, "rice", later(9)).hero
        val before = hb.count("cucumber")
        tell(again, hb, later(9)).let { ha = it.first; hb = it.second }
        assertEquals(before + 6, hb.count("cucumber"))
        assertEquals("rice", world.beds(hb)[2]!!.crop.item)
        assertEquals("rice", world.beds(ha)[2]!!.crop.item)
        // Both plant in the same bed at the same time. Both devices end up with the same plant.
        val x = world.plant(ha, 1, "cucumber", later(10)).hero
        val y = world.plant(hb, 1, "rice", later(10)).hero
        val rx = world.report(x); val ry = world.report(y)
        val x2 = world.absorb(x, rx, Letter("duo", world.card(y), listOf(SharedStep(90, ry.steps.single(), false))), later(10)).hero
        val y2 = world.absorb(y, ry, Letter("duo", world.card(x), listOf(SharedStep(91, rx.steps.single(), false))), later(10)).hero
        assertEquals(world.beds(x2)[1]!!.crop, world.beds(y2)[1]!!.crop)
        // Afterwards everybody keeps everything.
        assertEquals(setOf("garden", "shelf"), world.rooms(world.part(hb).hero))
    }

    @Test
    fun `an unknown room from a newer version does no harm`() {
        val h = world.pair(hero(), "duo", "Bor")
        val after = world.absorb(h, world.report(h), Letter("duo", Card("Bor"), listOf("room.tower", "gave.moon", "plant.9.1.rice", "plant.x", "plant.1.zz.rice").mapIndexed { i, s -> SharedStep(i + 1, s, false) }), noon).hero
        assertTrue(after.marks.isEmpty())
        assertEquals(5, after.friend!!.cursor)
    }

    @Test
    fun `a full room of the museum thanks each friend once`() {
        val hall = content.halls.first { it.id == "road" }
        var h = hero(place = "museum").let { it.copy(done = it.done + Done("paper.aya"), bag = hall.items.associateWith { 2 }) }
        assertEquals(hall.items.toSet(), world.offers(h).toSet())
        hall.items.dropLast(1).forEach { h = world.donate(h, it).hero }
        assertEquals("the friend brings the last piece", 0, h.count("map.old"))
        val p = world.pair(h, "duo", "Bor")
        val r = world.absorb(p, world.report(p), Letter("duo", Card("Bor"), listOf(SharedStep(1, "gave.${hall.items.last()}", false))), noon)
        assertEquals(1, r.hero.count("map.old"))
        assertEquals(h.coins + hall.coins, r.hero.coins)
        assertTrue(world.offers(r.hero).isEmpty())
        val again = world.absorb(r.hero, world.report(r.hero), Letter("duo", Card("Bor"), listOf(SharedStep(2, "gave.${hall.items.last()}", false))), noon)
        assertEquals("never twice", 1, again.hero.count("map.old"))
        assertTrue("fine pieces count as well", world.offers(h.copy(bag = mapOf("sage" to 1))).isNotEmpty())
    }

    @Test
    fun `an animal comes to whoever reads its signs, and stays`() {
        val base = hero(place = "street").let { it.copy(unlocked = setOf("pets"), done = it.done + Done("paws.hana"), bag = mapOf("fillet" to 9)) }
        assertNull("not at noon", world.shy(base, noon))
        val evening = Moment(20_000L * Moment.DAY + Moment.DAY / 2 + 1)
        val cat = world.shy(base, evening)!!
        val (r, first) = world.lure(base, cat.id, "fillet", evening, Random(1))!!
        assertEquals(8, r.hero.count("fillet"))
        assertNull("once a day", world.lure(r.hero, cat.id, "fillet", evening, Random(2)))
        var good = first
        while (!good.over) good = good.answer(good.mood!!.right)
        var bad = first
        while (!bad.over) bad = bad.answer(io.github.abecedapo.tabiji.rules.Patience.entries.first { it != bad.mood!!.right })
        assertTrue(world.befriend(r.hero, cat.id, bad, evening).hero.pets.isEmpty())
        val h = world.befriend(r.hero, cat.id, good, evening).hero
        assertEquals("cat", h.pet)
        assertTrue(world.loadout(h).critical > world.loadout(h.copy(pet = null)).critical)
        assertNull("only one without a veranda", world.lure(h.copy(place = "valley", bag = mapOf("meat" to 1)), "dog", "meat", noon, Random(1)))
        assertEquals("cat", world.card(h).pet.single())
        // Hungry animals help less, but none of them leaves.
        val hungry = world.digest(h, Moment(evening.millis + HUNGER))
        assertTrue(hungry.pets.getValue("cat").hungry)
        assertTrue(world.petBonus(hungry).critical in 1 until world.petBonus(h).critical)
        assertFalse(world.feed(hungry, "cat", "fillet", evening).hero.pets.getValue("cat").hungry)
        assertFalse("somebody looks after those at home", world.digest(world.lead(h, null, evening), Moment(evening.millis + 9 * HUNGER)).pets.getValue("cat").hungry)
    }

    @Test
    fun `animals learn one of two things at three levels`() {
        var h = hero().let { it.copy(pets = mapOf("dog" to Mate("Kuma", work = Raising.start(5) - 1)), pet = "dog") }
        assertTrue(world.open(h, "dog").isEmpty())
        val r = world.train(h, "dog", noon)
        assertTrue(News.Grown("dog", 5) in r.news)
        assertEquals(h.coins - TRAINING, r.hero.coins)
        assertFalse("once a day", world.canTrain(r.hero, "dog", noon))
        h = r.hero
        assertEquals(listOf(5), world.open(h, "dog"))
        val before = world.loadout(h).defense
        h = world.teach(h, "dog", 5, "dog.back")
        assertEquals(before + 5, world.loadout(h).defense)
        assertEquals("it cannot be learned twice", h, world.teach(h, "dog", 5, "dog.heart"))
        assertEquals("nor something of another animal", h, world.teach(h, "dog", 10, "cat.first"))
        assertEquals("Muri", world.rename(h, "dog", "  Muri ").pets.getValue("dog").name)
        assertEquals(h, world.rename(h, "dog", "  "))
        for (role in Role.entries) assertTrue(talent(role, Raising.MAX) != talent(role, 1))
    }

    @Test
    fun `patience is a matter of reading, not of luck`() {
        var careful = 0; var careless = 0
        repeat(400) { n ->
            val random = Random(n)
            var t = Taming.start(n.toLong(), 0, true)
            while (!t.over) t = t.answer(if (random.nextInt(8) == 0) Mood.entries.random(random).right else t.mood!!.right)
            if (t.won) careful++
            t = Taming.start(n.toLong(), 0, true)
            while (!t.over) t = t.answer(Mood.entries.random(random).right)
            if (t.won) careless++
        }
        println("won over: $careful of 400 with reading, $careless of 400 with guessing")
        assertTrue(careful > 260 && careless < 60)
    }

    @Test
    fun `trade pays for the way, but not forever`() {
        val h = hero(place = "market").copy(coins = 1000, bag = emptyMap())
        val profits = content.beings.values.filter { it.sells.isNotEmpty() }.flatMap { from -> from.sells.filter { content.item(it).kind == Kind.GOODS }.map { from to it } }.map { (from, item) ->
            var x = h
            repeat(10) { x = world.buy(x, item, from.id).hero }
            val to = content.beings.values.first { it.sells.isNotEmpty() && item !in it.sells }
            repeat(10) { x = world.sell(x, item, to.id, noon).hero }
            (x.coins - h.coins).also { println("10 x $item: $it coins") }
        }
        assertTrue(profits.all { it in -40..260 })
        assertTrue(profits.average() > 20)
        val fan = h.copy(bag = mapOf("goods.fan" to 1), done = h.done + Done("start.trade") + Done("trade.jun"))
        assertFalse("where it comes from it counts for nothing", "trade.sell" in world.sell(fan, "goods.fan", "setsu", noon).hero.doneSteps)
        assertTrue("trade.sell" in world.sell(fan, "goods.fan", "mina", noon).hero.doneSteps)
    }

    @Test
    fun `festivals follow the real calendar`() {
        assertEquals("yearend", world.festival(on(12, 29))?.id)
        assertEquals("newyear", world.festival(on(1, 1))?.id)
        assertEquals("setsubun", world.festival(on(2, 3))?.id)
        assertEquals("tanabata", world.festival(on(7, 7))?.id)
        assertNull(world.festival(on(5, 5)))
        val days = generateSequence(LocalDate.of(2028, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2028 }
        assertTrue("never two at once", days.all { d -> content.festivals.count { it.holds(d) } <= 1 })
        val h = hero(place = "school")
        assertEquals(listOf("fest.newyear"), world.beings(h, on(1, 2)).map { it.id }.filter { it.startsWith("fest") })
        assertTrue(world.beings(h, on(5, 5)).none { it.id.startsWith("fest") })
        // The greeting pays once a day, and every year again.
        val t = world.begin(h, "fest.newyear", on(1, 2))!!
        val r = world.answer(h, t, 0, on(1, 2)).result.hero
        assertTrue(r.coins > h.coins)
        assertEquals("fest.newyear.menu", world.begin(r, "fest.newyear", on(1, 2))!!.talk)
        assertEquals("fest.newyear.day", world.begin(r, "fest.newyear", Moment(on(1, 2).millis + Moment.DAY))!!.talk)
    }

    @Test
    fun `somebody is on the road now and then`() {
        val h = hero(place = "valley")
        val met = (0 until 300).mapNotNull { world.encounter(h, noon, Random(it)) }
        assertTrue("${met.size}", met.size in 40..95)
        assertTrue(met.map { it.second.being }.toSet().size >= 4)
        assertNull("only once a day", world.encounter(met.first().first, noon, Random(0)))
        val fresh = world.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
        (0 until 300).mapNotNull { world.encounter(fresh, noon, Random(it)) }.forEach { (x, t) -> assertTrue(world.view(x, t, noon).replies.isNotEmpty()) }
        assertTrue("nobody of them stands around", content.places.keys.all { p -> world.beings(h.copy(place = p), noon).none { it.road.isNotEmpty() } })
    }

    @Test
    fun `a full bag does not hide a place`() {
        val night = Moment(20_000L * Moment.DAY + Moment.DAY - 1)
        val full = hero(place = "trail").let { h -> h.copy(known = h.known - "hollow", bag = content.items.values.filter { it.kind != Kind.QUEST }.take(World.SPACE).associate { it.id to 1 }) }
        assertEquals(0, world.space(full))
        val r = world.search(full, night, Random(1)).hero
        assertTrue("hollow" in r.known)
        assertEquals("and nothing gets lost", full.bag, r.bag)
    }

    @Test
    fun `the chest, the shelf and the bath`() {
        var h = hero().with("shelf", "hearth", "bath").let { it.copy(bag = it.bag + ("daruma" to 1)) }
        h = world.stow(h, "rice", 3).hero
        assertEquals(2, h.count("rice")); assertEquals(3, h.chest["rice"])
        assertEquals(h, world.stow(h, "rice", 9).hero)
        h = world.fetch(h, "rice", 3).hero
        assertEquals(5, h.count("rice")); assertTrue(h.chest.isEmpty())
        val before = world.loadout(h).health
        h = world.show(h, "daruma").hero
        assertEquals(before + 2, world.loadout(h).health); assertEquals(0, h.count("daruma"))
        assertEquals("only keepsakes", h, world.show(h, "rice").hero)
        assertEquals(1, world.show(h, "daruma").hero.count("daruma"))
        assertTrue(world.canBathe(h, noon))
        val clean = world.bathe(h, noon).hero
        assertEquals(before + 22, world.loadout(clean).health)
        assertFalse(world.canBathe(clean, noon))
        assertNull(world.digest(clean, later(1)).meal)
    }
}
