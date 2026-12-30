package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.DuelEnd
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Sparring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CircleTest {
    private val world = World(Content.load())
    private val now = Moment(20_450L * 86_400_000L + 5_000)
    private val hero = world.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero.copy(
        known = world.content.places.keys, unlocked = world.content.unlocks.map { it.id }.toSet(), done = world.content.quests.values.flatMap { q -> listOf(Done("start.${q.id}")) + q.steps.map { Done(it.id) } },
        learned = setOf("lesson.h1"), coins = 100, bag = mapOf("branch.oak" to 9, "remedy" to 2, "resin" to 3),
    )

    // ---- Trades

    /** Nothing may ever be in two bags or in none, whatever gets lost, comes late or is asked twice. */
    @Test
    fun `trades never copy or lose anything`() {
        val things = listOf("branch.oak", "resin", COINS, "remedy")
        fun all(h: Hero, item: String) = world.spare(h, item) + h.deals.filter { it.down.first == item }.sumOf { it.down.second }
        for (seed in 1..400) {
            val random = Random(seed)
            var a = hero
            var b = hero.copy(name = "Bor")
            val server = linkedMapOf<String, Trade>()
            val totals = things.associateWith { all(a, it) + all(b, it) }
            fun seen(mine: Boolean) = server.values.map { if (mine) it else it.copy(mine = !it.mine, with = "a", name = "Ana") }
            repeat(120) { n ->
                when (random.nextInt(8)) {
                    0 -> { val (x, y) = things.shuffled(random); a = world.offer(a, "t$n", "b", "Bor", x, random.nextInt(1, 9), y, random.nextInt(1, 9)).hero }
                    // The answer of the server may get lost, so the game sends the same again.
                    1 -> a.deals.filter { !it.sent }.forEach { d -> server.putIfAbsent(d.id, Trade(d.id, "b", "Bor", true, d.item, d.count, d.wants, d.wanted, TradeState.OPEN)); if (random.nextBoolean()) a = world.dealt(a, listOf(d.id)) }
                    2 -> seen(false).filter { it.state == TradeState.OPEN }.randomOrNull(random)?.let { b = world.agree(b, it).hero }
                    3 -> b.deals.forEach { d -> server.computeIfPresent(d.id) { _, t -> if (t.state == TradeState.OPEN) t.copy(state = TradeState.DONE) else t } }
                    4 -> server.values.filter { it.state == TradeState.OPEN }.randomOrNull(random)?.let { server[it.id] = it.copy(state = if (random.nextBoolean()) TradeState.WITHDRAWN else TradeState.DECLINED) }
                    5, 6 -> repeat(2) { a = world.settleTrades(a, seen(true)).hero }
                    else -> repeat(2) { b = world.settleTrades(b, seen(false)).hero }
                }
                // Between a done trade and both payments a thing is on nobody's table, so count only what the server still holds open.
                assertTrue(things.all { all(a, it) >= 0 && all(b, it) >= 0 })
                assertTrue(a.bag.values.all { it > 0 } && b.bag.values.all { it > 0 } && a.coins >= 0 && b.coins >= 0)
            }
            a.deals.filter { !it.sent }.forEach { d -> if (d.id !in server) a = world.takeBack(a, d.id).hero }
            b.deals.forEach { d -> server.computeIfPresent(d.id) { _, t -> if (t.state == TradeState.OPEN) t.copy(state = TradeState.DONE) else t } }
            server.replaceAll { _, t -> if (t.state == TradeState.OPEN) t.copy(state = TradeState.WITHDRAWN) else t }
            a = world.settleTrades(a, seen(true)).hero
            b = world.settleTrades(b, seen(false)).hero
            assertEquals("seed $seed", emptyList<Deal>(), a.deals + b.deals)
            assertEquals("seed $seed", totals, things.associateWith { all(a, it) + all(b, it) })
        }
    }

    @Test
    fun `what cannot be traded stays in the bag`() {
        fun refused(h: Hero, item: String, count: Int, wants: String, wanted: Int) = assertEquals(h, world.offer(h, "x", "b", "Bor", item, count, wants, wanted).hero)
        refused(hero, "branch.oak", 10, COINS, 5)
        refused(hero, "branch.oak", 0, COINS, 5)
        refused(hero, "branch.oak", 1, "branch.oak", 5)
        refused(hero, COINS, 101, "branch.oak", 1)
        world.content.items.values.first { it.kind == Kind.QUEST }.let { q -> refused(hero.copy(bag = hero.bag + (q.id to 1)), q.id, 1, COINS, 5); refused(hero, "branch.oak", 1, q.id, 1) }
        val full = (0 until MOST_DEALS + 3).fold(hero.copy(coins = 999)) { h, i -> world.offer(h, "d$i", "b", "Bor", COINS, 1, "branch.oak", 1).hero }
        assertEquals(MOST_DEALS, full.deals.size)
        assertTrue("a point from before a trade cannot be loaded", !world.mayRestore(full, hero))
    }

    @Test
    fun `a gift to a friend outlives the companion`() {
        val h = world.send(hero, "branch.oak", 2, "For you", "g1", to = "bor").hero
        assertEquals(7, h.count("branch.oak"))
        assertEquals("nobody travels along", hero, world.send(hero, "branch.oak", 2, "", "g2").hero)
        val together = world.send(world.pair(h, "duo", "Cene"), "branch.oak", 1, "", "g3").hero
        val alone = world.part(together).hero
        assertEquals(listOf("g1"), alone.outbox.map { it.id })
        assertEquals(7, alone.count("branch.oak"))
        assertEquals(9, world.returned(alone, "g1").hero.count("branch.oak"))
    }

    // ---- Contests

    @Test
    fun `there is a contest of every kind on every day, and the village takes part`() {
        val firsts = mutableMapOf<String, Int>()
        for (day in 20_000L..20_400L) for (d in Discipline.entries) {
            val m = world.meeting(day, d)
            assertEquals(m, world.meeting(day, d))
            if (d == Discipline.FISHING) assertTrue(m.fish.size == d.tries && m.fish.distinct().size == d.tries && m.fish.zipWithNext().all { (a, b) -> a.strength <= b.strength })
            if (d == Discipline.TRACKING) assertEquals(d.tries, m.quarries.distinct().size)
            val all = world.villagers(hero, day, d)
            assertEquals(4, all.map { it.name }.distinct().size)
            firsts.merge(ranking(all).first().second.name, 1, Int::plus)
        }
        println("contests: first places in 401 days $firsts")
        assertTrue("many people win", firsts.size >= 10)
        val young = hero.copy(known = setOf("square"))
        for (d in Discipline.entries) assertEquals("the village is enough", 4, world.villagers(young, 20_010, d).size)
    }

    @Test
    fun `a contest counts once a day, and a friend with more points takes nothing away`() {
        val day = now.contestDay
        val d = Discipline.WORDS
        val r = world.enter(hero, d, day, 180, now)
        assertEquals(1, r.hero.contests.getValue("words").rank)
        assertEquals(mapOf("words.1" to 1), r.hero.ribbons)
        assertTrue(r.hero.coins > hero.coins)
        assertEquals(r.hero, world.enter(r.hero, d, day, 180, now).hero)
        assertEquals("nobody goes back to yesterday", r.hero, world.enter(r.hero, d, day - 1, 180, now).hero)
        assertNotEquals(r.hero, world.enter(r.hero, d, day + 1, 0, now).hero)
        val table = ranking(world.villagers(hero, day, d) + Placed("Ana", 180, me = true) + Placed("Bor", 180, friend = "b"))
        assertEquals(listOf(1, 1), table.take(2).map { it.first })
        assertTrue("oneself stands above others with the same points", table.first().second.me)
        assertEquals("without lessons there are no words", hero.copy(learned = emptySet()), world.enter(hero.copy(learned = emptySet()), d, day, 180, now).hero)
    }

    // ---- Duels

    @Test
    fun `the people of the ladder get better, and each opens the next`() {
        val good = Sparring(listOf(3, 3, 3, 1), reads = 60)
        val plain = Sparring(listOf(3, 3, 3, 1), reads = 0)
        fun share(who: Sparring, r: Rival) = (1..3000L).map { seed ->
            var s = Duel.start(seed * 7919)
            val heads = List(2) { SeededRandom(seed * 31 + it) }
            while (!s.over) s = Duel.resolve(s, mapOf(0 to who.move(s, 0, heads[0]), 1 to r.sparring.move(s, 1, heads[1]))).state
            s.end
        }.let { e -> e.count { it == DuelEnd.FIRST } * 100 / e.size }
        val rates = world.content.rivals.map { r -> share(good, r) to share(plain, r) }
        world.content.rivals.zip(rates).forEach { (r, n) -> println("rival ${r.being}: a reader wins ${n.first}%, somebody who cannot read ${n.second}%") }
        assertTrue("the first ones are friendly", rates.first().first >= 70 && rates.first().second >= 45)
        assertTrue("the last one can be beaten", rates.last().first in 25..60)
        assertTrue("reading helps against all of them", rates.all { it.first >= it.second + 8 })
        var h = hero
        world.content.rivals.forEachIndexed { i, r ->
            assertEquals(i + 1, world.rivals(h).count { it.second })
            val once = world.afterDuel(h, r, "k$i", true, now)
            assertEquals("paid once", once.hero, world.afterDuel(once.hero, r, "k$i", true, now).hero)
            assertEquals(h.coins + r.coins, once.hero.coins)
            h = once.hero
        }
        val again = world.afterDuel(h, world.content.rivals.last(), "again", true, now).hero
        assertEquals("the reward comes once", h.coins, again.coins)
        assertEquals(mapOf(FRIENDS to 1), world.afterDuel(hero, null, "f", true, now).hero.duels)
        assertEquals(emptyMap<String, Int>(), world.afterDuel(hero, null, "f", false, now).hero.duels)
    }

    // ---- Milestones and the profile

    @Test
    fun `every milestone can be reached, and a private one is not shown`() {
        val c = world.content
        val fresh = world.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
        assertTrue("nobody begins with half of them", world.feats(fresh).sumOf { it.reached } <= 1)
        val most = mapOf(
            "places" to c.places.size, "quests" to c.quests.size, "level" to Levels.MAX, "bonds" to c.beings.count { it.value.place != null }, "fish" to c.fish.size, "foes" to c.enemies.size, "depth" to 8, "pets" to c.pets.size, "rooms" to c.rooms.size,
            "museum" to c.wanted.size, "duels" to c.rivals.size, "words" to c.words.size, "lessons" to 87, "chapters" to 15,
        )
        c.feats.forEach { f ->
            assertEquals("three goals that grow for ${f.id}", f.goals.sorted().distinct(), f.goals)
            most[f.measure]?.let { assertTrue("${f.id}: ${f.goals.last()} of $it", f.goals.last() <= it) }
        }
        val open = world.sheet(hero, learning = true)
        val closed = world.sheet(hero, learning = false)
        assertTrue("lessons" in open.numbers && "lessons" !in closed.numbers && "words" !in closed.numbers && "chapters" !in closed.numbers)
        assertTrue(c.feats.filter { it.learning }.none { it.id in closed.feats })
        assertTrue("coins and bag are nobody's business", open.numbers.keys.none { it in setOf("coins", "bag") })
    }
}
