package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class WorldTest {
    private val content = Content.load()
    private val world = World(content)
    private val noon = Moment(20_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private fun at(part: DayPart, day: Long = 20_000) = Moment(day * Moment.DAY + part.ordinal * (Moment.DAY / 4) + 1)

    private fun hero(style: Style = Style.BLADE, name: String = "Ana") = world.create(name, Look(), style, Difficulty.NORMAL, Reading.NEW).hero

    /** Someone who knows nothing and tries everything. */
    private inner class Wanderer(var hero: Hero, val random: Random) {
        var talking: Talking? = null
        var fights = 0

        fun move(now: Moment, fight: Boolean = true) {
            talking?.let { t ->
                val view = world.view(hero, t, now)
                assertTrue("${t.talk} says nothing", view.say.isNotBlank() && '{' !in view.say)
                assertTrue("${t.talk} has no reply for ${hero.done}", view.replies.isNotEmpty())
                val a = world.answer(hero, t, view.replies[random.nextInt(view.replies.size)].index, now)
                hero = a.result.hero
                talking = a.next
                return
            }
            when (random.nextInt(6)) {
                0 -> world.paths(hero).filter { it.open }.let { p -> hero = world.travel(hero, p[random.nextInt(p.size)].place.id).hero }
                1 -> hero = world.search(hero, now, random).hero
                2 -> world.foe(hero)?.let { if (fight) hero = world.afterFight(hero, it, "f${fights++}", Outcome.WON, 0, now, random).hero }
                3 -> world.decision(hero)?.let { hero = world.choose(hero, it.id, it.choice!!.options[random.nextInt(2)].id, now).hero }
                4 -> hero.bag.keys.toList().let { b -> if (b.isNotEmpty()) hero = world.wear(hero, b[random.nextInt(b.size)]).hero }
                else -> world.beings(hero).let { b -> if (b.isNotEmpty()) talking = world.begin(hero, b[random.nextInt(b.size)].id, now) }
            }
        }
    }

    @Test
    fun `someone who tries everything finishes every quest alone`() {
        repeat(200) { n ->
            val random = Random(n)
            val w = Wanderer(hero(Style.entries[n % 4]), random)
            var steps = 0
            val solo = content.quests.keys - "gift"
            while (solo.any { q -> content.quests.getValue(q).steps.any { it.id !in w.hero.doneSteps } }) {
                if (++steps > 40_000) fail("stuck at ${w.hero.place} with ${world.quests(w.hero).mapNotNull { it.current?.id }} and ${w.hero.known}")
                w.move(Moment(noon.millis + steps * 60_000L))
            }
            assertTrue("${w.hero.level}", w.hero.level in 3..9)
            assertFalse("a quest item was left over", w.hero.bag.keys.any { content.item(it).kind == Kind.QUEST })
            assertTrue(w.hero.bag.values.all { it > 0 } && w.hero.coins > 0)
            assertEquals(w.hero, Saves.read(Saves.write(w.hero)))
        }
    }

    /** The shared part of the server: a numbered list of steps, the votes and the gifts. */
    private class Table {
        val steps = mutableListOf<Pair<Int, String>>()
        val votes = mutableMapOf<Pair<Int, String>, String>()
        val gifts = mutableListOf<Triple<Int, Gift, Boolean>>()

        fun answer(seat: Int, r: Report, friend: Card): Letter {
            r.steps.forEach { s -> if (steps.none { it.second == s }) steps += seat to s }
            r.votes.forEach { (step, option) -> votes[seat to step] = option }
            return Letter(
                "duo", friend,
                steps.withIndex().filter { it.index + 1 > r.after }.map { SharedStep(it.index + 1, it.value.second, it.value.first == seat) },
                votes.filterKeys { it.first != seat }.map { FriendVote(it.key.second, it.value) },
            )
        }
    }

    @Test
    fun `a pair finishes every quest together, in any order and with a bad connection`() {
        var shared = 0
        repeat(150) { n ->
            val random = Random(n)
            val table = Table()
            val pair = listOf("Ana", "Bor").mapIndexed { i, name -> Wanderer(world.pair(hero(Style.entries[(n + i) % 4], name), "duo", "?"), random) }
            var steps = 0
            val all = content.steps.keys
            while (pair.any { !it.hero.doneSteps.containsAll(all) }) {
                if (++steps > 60_000) fail("stuck: ${pair.map { p -> world.quests(p.hero).mapNotNull { it.current?.id } }} votes ${pair.map { it.hero.votes }}")
                val now = Moment(noon.millis + steps * 30_000L)
                val seat = random.nextInt(2)
                val me = pair[seat]
                me.move(now)
                if (random.nextInt(4) == 0) me.hero.bag.keys.filter { content.item(it).tradable }.randomOrNull(random)?.let { item ->
                    val id = "g$n-$steps"
                    val after = world.send(me.hero, item, 1, "", id)
                    if (after.hero !== me.hero) {
                        me.hero = world.arrived(after.hero, id)
                        table.gifts += Triple(seat, Gift(id, item, 1, "", mine = false, taken = false), false)
                    }
                }
                // Opening the same gift twice, as after a lost answer, gives it once.
                val waiting = world.waiting(me.hero, table.gifts.filter { it.first != seat }.map { it.second })
                if (random.nextInt(5) == 0) waiting.forEach { g -> repeat(2) { me.hero = world.unwrap(me.hero, g).hero } }
                if (random.nextInt(3) == 0) {
                    val report = world.report(me.hero)
                    val letter = table.answer(seat, report, world.card(pair[1 - seat].hero))
                    // Sometimes the answer is lost, sometimes the hero has moved on before it arrives.
                    if (random.nextInt(4) > 0) {
                        if (random.nextBoolean()) me.move(now)
                        me.hero = world.absorb(me.hero, report, letter, now).hero
                    }
                }
            }
            val (a, b) = pair.map { it.hero }
            assertEquals("fight $n: one decision for both", a.choices, b.choices)
            shared += a.done.count { it.by == "Bor" } + b.done.count { it.by == "Ana" }
            assertTrue(a.done.map { it.step }.toSet().size == a.done.size && b.done.map { it.step }.toSet().size == b.done.size)
            assertFalse(pair.any { p -> p.hero.bag.keys.any { content.item(it).kind == Kind.QUEST } })
        }
        println("steps that one did for the other: $shared")
        assertTrue(shared > 500)
    }

    @Test
    fun `old steps stay private and new ones count for both`() {
        val a = hero().let { it.copy(done = it.done + Done("boar.elder") + Done("boar.smith")) }
        val paired = world.pair(a, "duo", "Bor")
        assertTrue(world.report(paired).steps.isEmpty())
        assertEquals(0, world.report(paired).after)
        val b = world.pair(hero(name = "Bor"), "duo", "Ana")
        val r = world.report(b)
        val after = world.absorb(b, r, Letter("duo", world.card(a), listOf(SharedStep(8, "parcel.umi", mine = false))), noon)
        assertEquals("Ana", after.hero.done.first { it.step == "parcel.umi" }.by)
        assertEquals("the parcel is gone as well", 0, after.hero.count("parcel"))
        assertEquals("both get the reward", 1, after.hero.count("trout.smoked"))
        assertTrue(News.Finished("parcel") in after.news)
        assertTrue("what the friend did is not sent back", world.report(after.hero).steps.isEmpty())
    }

    @Test
    fun `a friendship begins and ends with the server`() {
        val a = hero()
        val letter = Letter("one", Card("Bor"), listOf(SharedStep(1, "boar.elder", mine = false)))
        val r = world.report(a)
        val met = world.absorb(a, r, letter, noon).hero
        assertEquals(Bond("one", "Bor", 0), met.friend)
        assertFalse("steps wait for the next report", "boar.elder" in met.doneSteps)
        val next = world.absorb(met, world.report(met), letter, noon).hero
        assertTrue("boar.elder" in next.doneSteps)
        assertEquals(1, next.friend!!.cursor)
        assertNull(world.absorb(next, world.report(next), null, noon).hero.friend)
        assertEquals("a new friend starts from zero", Bond("two", "Cene", 0), world.absorb(next, world.report(next), Letter("two", Card("Cene")), noon).hero.friend)
    }

    @Test
    fun `a pair decides together, a missing friend does not block`() {
        val done = content.quests.getValue("boar").steps.takeWhile { it.id != "boar.choice" }.map { Done(it.id) }
        val a = world.pair(hero().let { it.copy(done = it.done + done, bag = it.bag + ("charm.broken" to 1)) }, "duo", "Bor")
        val mine = world.choose(a, "boar.choice", "promise", noon).hero
        assertNull("not decided yet", mine.choices["boar.choice"])
        val r = world.report(mine)
        fun answer(vote: String?, later: Long = 0) = world.absorb(
            mine, r, Letter("duo", Card("Bor"), votes = listOfNotNull(vote?.let { FriendVote("boar.choice", it) })), Moment(noon.millis + later),
        ).hero
        assertNull(answer(null).choices["boar.choice"])
        assertNull("they disagree", answer("clasp", World.PATIENCE * 3).choices["boar.choice"])
        assertEquals("promise", answer("promise").choices["boar.choice"])
        assertEquals(1, answer("promise").count("charm.forest"))
        assertEquals(0, answer("promise").count("charm.broken"))
        assertEquals("promise", answer(null, World.PATIENCE + 1).choices["boar.choice"])
        assertEquals("alone again, the own choice counts", "promise", world.part(mine).hero.choices["boar.choice"])
        val alone = world.choose(a.copy(friend = null), "boar.choice", "clasp", noon).hero
        assertEquals(1, alone.count("clasp.boarstone"))
    }

    @Test
    fun `equipment moves between bag and body without getting lost`() {
        var h = hero().copy(bag = mapOf("shield.round" to 1, "bow.hunting" to 1, "ring.sun" to 1, "charm.forest" to 1, "clasp.boarstone" to 1))
        fun total() = (h.bag.values.sum() + h.worn.size)
        val before = total()
        h = world.wear(h, "shield.round").hero
        assertEquals("shield.round", h.worn[Slot.SHIELD])
        h = world.wear(h, "bow.hunting").hero
        assertNull("a bow needs both hands", h.worn[Slot.SHIELD])
        h = world.wear(h, "shield.round").hero
        assertNull(h.worn[Slot.WEAPON])
        listOf("ring.sun", "charm.forest", "clasp.boarstone").forEach { h = world.wear(h, it).hero }
        assertEquals(setOf("clasp.boarstone", "charm.forest"), setOf(h.worn[Slot.TRINKET], h.worn[Slot.TRINKET_2]))
        assertEquals(before, total())
        h = world.takeOff(h, Slot.TRINKET).hero
        assertEquals(before, total())
        assertEquals(h, world.wear(h, "sword.militia").hero)
    }

    @Test
    fun `trade never makes money from nothing`() {
        for (charisma in 2..30) for (bond in 0..100 step 10) {
            val h = hero().copy(attributes = mapOf(Attribute.CHARISMA to charisma), bonds = mapOf("mina" to bond))
            content.items.values.filter { it.tradable }.forEach { assertTrue(world.sellPrice(h, it.id, "mina") < world.buyPrice(h, it.id, "mina")) }
        }
        val poor = hero()
        assertEquals("nothing happens without coins", poor, world.buy(poor, "sword.militia", "mina").hero)
        val rich = world.buy(poor.copy(coins = 500), "sword.militia", "mina").hero
        assertEquals(1, rich.count("sword.militia"))
        assertEquals("Tetsu does not trade", rich, world.buy(rich, "sword.militia", "tetsu").hero)
        assertTrue(world.sell(rich, "sword.militia", "mina").hero.coins < 500)
        val parcel = poor.copy(bag = mapOf("parcel" to 1))
        assertEquals(parcel, world.sell(parcel, "parcel", "mina").hero)
        assertEquals(parcel, world.discard(parcel, "parcel").hero)
    }

    @Test
    fun `a reward is paid once, and the same fight pays less each time`() {
        val h = hero().let { it.copy(place = "clearing", done = it.done + content.quests.getValue("boar").steps.take(4).map { s -> Done(s.id) }) }
        val foe = world.foe(h)!!
        val won = world.afterFight(h, foe, "one", Outcome.WON, 2, noon, Random(1)).hero
        assertTrue("boar.fight" in won.doneSteps)
        assertEquals("used remedies are gone", 0, won.count("remedy"))
        assertEquals(won, world.afterFight(won, foe, "one", Outcome.WON, 0, noon, Random(1)).hero)
        val second = world.afterFight(won, foe, "two", Outcome.WON, 0, noon, Random(1)).hero
        val third = world.afterFight(second, foe, "three", Outcome.WON, 0, noon, Random(1)).hero
        assertEquals(30, second.xp - won.xp)
        assertEquals(15, third.xp - second.xp)
        assertEquals(60, world.afterFight(third, foe, "four", Outcome.WON, 0, Moment(noon.millis + Moment.DAY), Random(1)).hero.xp - third.xp)
        val lost = world.afterFight(h.copy(meal = "berries"), foe, "x", Outcome.LOST, 1, noon, Random(1)).hero
        assertFalse("boar.fight" in lost.doneSteps)
        assertNull(lost.meal)
    }

    @Test
    fun `greetings follow the clock`() {
        val h = hero().copy(words = setOf("ohayou", "konnichiwa", "konbanwa"), done = listOf(Done("start.boar")) + content.quests.getValue("boar").steps.map { Done(it.id) })
        for ((part, right) in listOf(DayPart.MORNING to 0, DayPart.DAY to 1, DayPart.EVENING to 2, DayPart.NIGHT to 2)) {
            val now = at(part)
            assertEquals(part, now.part)
            val talk = world.begin(h, "haru", now)!!
            assertEquals("haru.greet", talk.talk)
            val good = world.answer(h, talk, right, now)
            assertEquals(3, world.bond(good.result.hero, "haru"))
            assertEquals("haru.after", good.next!!.talk)
            assertNotEquals("haru.greet", world.begin(good.result.hero, "haru", now)!!.talk)
            assertEquals(0, world.bond(world.answer(h, talk, (right + 1) % 3, now).result.hero, "haru"))
        }
    }

    @Test
    fun `the hidden place shows itself at night`() {
        val h = hero().copy(place = "trail", known = setOf("square", "edge", "trail"))
        assertFalse(world.paths(h).any { it.place.id == "hollow" })
        assertTrue("hollow" in world.search(h, at(DayPart.NIGHT), Random(4)).hero.known)
        val day = world.search(h, at(DayPart.DAY), Random(4)).hero
        assertFalse("once a day is enough", world.canSearch(day, at(DayPart.DAY)))
        assertTrue(world.canSearch(day, at(DayPart.DAY, 20_001)))
        assertFalse(world.canSearch(h.copy(place = "square"), noon))
    }

    @Test
    fun `gifts leave one bag and arrive in the other`() {
        val a = world.pair(hero(), "duo", "Bor")
        assertEquals("without a friend nothing leaves", hero(), world.send(hero(), "remedy", 1, "", "g").hero)
        assertEquals("not more than there is", a, world.send(a, "remedy", 3, "", "g").hero)
        val sent = world.send(a, "remedy", 2, "  for the boar ", "g1").hero
        assertEquals(0, sent.count("remedy"))
        assertEquals("for the boar", sent.outbox.single().note)
        assertEquals("an unsent gift returns when the friendship ends", 2, world.part(sent).hero.count("remedy"))
        assertFalse("no way back past a gift", world.mayRestore(sent, a))
        val gift = Gift("g1", "remedy", 2, "", mine = false, taken = false)
        val b = world.pair(hero(name = "Bor"), "duo", "Ana")
        assertEquals(4, world.unwrap(world.unwrap(b, gift).hero, gift).hero.count("remedy"))
        assertTrue(world.waiting(b, listOf(gift, gift.copy(id = "own", mine = true), gift.copy(id = "new", item = "from.a.newer.game"))).single() == gift)
    }

    @Test
    fun `levels follow the curve and give points`() {
        assertEquals(1, Levels.of(0)); assertEquals(1, Levels.of(99)); assertEquals(2, Levels.of(100)); assertEquals(3, Levels.of(383))
        assertEquals(Levels.MAX, Levels.of(Int.MAX_VALUE))
        val h = hero().copy(points = 1)
        val up = world.raise(h, Attribute.WISDOM).hero
        assertEquals(world.loadout(h).healing + 3, world.loadout(up).healing)
        assertEquals(up, world.raise(up, Attribute.WISDOM).hero)
    }

    private fun careful(s: FightState): Choice {
        val me = s.fighters[0]
        val i = s.intent
        return when {
            i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
            Choice.POTION in Fight.choicesFor(s, 0) && me.hp <= 24 -> Choice.POTION
            i == Intent.Harden -> Choice.BREAK
            else -> Choice.ATTACK
        }
    }

    private fun rate(l: Loadout, pick: (FightState) -> Choice) = (1..2000).count {
        var s = Fight.start(it * 7919L, listOf(l))
        while (!s.over) s = Fight.resolve(s, mapOf(0 to pick(s))).state
        s.outcome == Outcome.WON
    } / 20

    @Test
    fun `the opening fight is fair for every style`() {
        for (style in Style.entries) {
            var h = hero(style).let { it.copy(xp = 100, bag = it.bag + ("remedy" to 3) + ("boots.trail" to 1)) }
            h = world.wear(h, "boots.trail").hero
            val good = rate(world.loadout(h), ::careful)
            val mash = rate(world.loadout(h)) { s -> if (Choice.ATTACK in Fight.choicesFor(s, 0)) Choice.ATTACK else Choice.GUARD }
            println("$style ${world.loadout(h)} careful=$good% mash=$mash%")
            assertTrue("$style careful $good", good in 78..98)
            assertTrue("$style mash $mash", mash <= good - 15)
        }
    }
}
