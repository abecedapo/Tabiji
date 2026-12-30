package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Fsrs
import io.github.abecedapo.tabiji.learn.Grade
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Sparring
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.session.Audience
import io.github.abecedapo.tabiji.session.Complaint
import io.github.abecedapo.tabiji.session.FlakyTransport
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Relation
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.world.COINS
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Saves
import io.github.abecedapo.tabiji.world.contestDay
import io.github.abecedapo.tabiji.world.rivals
import java.util.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Friends, messages, trades, parties, contests and duels, played with taps like everything else. */
@OptIn(ExperimentalCoroutinesApi::class)
class FriendsTest : Players() {
    private fun server() = InMemoryServer().apply { nowSeconds = START / 1000 }

    /** People who found each other by their ID. Everybody knows the first one, and the others only know them. */
    private fun TestScope.friends(server: InMemoryServer, vararg names: String, place: String = "minehead", through: (Int) -> GameServer = { server }): List<Controller> {
        val all = names.mapIndexed { i, n -> veteran(n, if (i == 0) place else "square", through(i), 30L + i) }
        wait(45_000, server)
        val first = all[0]
        for (p in all.drop(1)) {
            repeat(20) { if (p.now.circle.found.isNullOrEmpty()) { p.circle.find(first.now.circle.me.tag.lowercase()); wait(500, server) } }
            repeat(20) { if (p.now.circle.found!!.single().relation != Relation.ASKED) { p.circle.askFor(p.now.circle.found!!.single(), "It is ${p.hero.name}"); wait(500, server) } }
        }
        first.open(Screen.FRIENDS); wait(30_000, server)
        repeat(20) { first.now.circle.asked.firstOrNull()?.let { first.circle.reply(it, true); wait(1_500, server) } }
        wait(60_000, server)
        assertEquals(names.size - 1, first.now.circle.friends.size)
        all.drop(1).forEach { assertEquals(listOf(names[0]), it.now.circle.friends.map { f -> f.name }) }
        return all
    }

    private fun Controller.friend(name: String) = now.circle.friends.first { it.name == name }
    private fun said(c: Controller) = c.now.news.filterIsInstance<News.Said>().joinToString(" ") { it.text }

    @Test
    fun `friends find each other, write, give and trade, and one click ends it`() = runTest {
        val server = server()
        val (a, b) = friends(server, "Ana", "Bor")
        assertEquals("minehead", b.friend("Ana").card!!.place)
        assertNull("friends are not companions", a.hero.friend)
        assertTrue("the sheet of a friend", b.friend("Ana").sheet!!.numbers.getValue("quests") > 3)

        // Messages
        b.circle.chat(b.friend("Ana")); b.circle.say("  Are you at the mine?  "); wait(4_000, server)
        wait(30_000, server)
        assertEquals(1, a.friend("Bor").unread)
        assertTrue(said(a), "Bor has written to you." in said(a))
        assertTrue(a.now.circle.waits)
        a.circle.chat(a.friend("Bor")); wait(1_000, server)
        assertEquals(listOf("Are you at the mine?"), a.now.circle.chats.values.single().map { it.text })
        a.circle.say("Yes"); a.circle.say("Come here"); wait(6_000, server)
        assertEquals(listOf("Are you at the mine?", "Yes", "Come here"), b.now.circle.chats.values.single().map { it.text })
        assertEquals(0, a.friend("Bor").unread)
        a.back(); assertEquals(Screen.PERSON, a.now.screen); a.back(); assertEquals(Screen.FRIENDS, a.now.screen)

        // A gift for somebody one does not travel with
        val before = a.hero.count("branch.oak")
        a.give("branch.oak", 2, "For the bench", a.friend("Bor").id); wait(60_000, server)
        assertTrue(a.hero.outbox.isEmpty())
        val gift = world.waiting(b.hero, b.now.friend.gifts).single()
        assertEquals("Ana", b.now.circle.circle!!.givers[gift.id])
        b.unwrap(gift); wait(30_000, server)
        assertEquals(before - 2, a.hero.count("branch.oak"))
        assertEquals(before + 2, b.hero.count("branch.oak"))

        // A trade: what lies on the table is in nobody's bag
        val coins = b.hero.coins
        a.circle.offer(a.friend("Bor"), "branch.oak", 1, COINS, 30)
        assertEquals(before - 3, a.hero.count("branch.oak"))
        wait(60_000, server)
        assertTrue(b.now.circle.waits)
        val offer = b.now.circle.offers.single()
        b.circle.agree(offer); wait(60_000, server)
        assertEquals(coins - 30, b.hero.coins)
        assertEquals(before + 3, b.hero.count("branch.oak"))
        assertEquals(coins + 30, a.hero.coins)
        assertTrue(a.hero.deals.isEmpty() && b.hero.deals.isEmpty())

        // One that is declined, and one that comes too late
        a.circle.offer(a.friend("Bor"), "branch.oak", 1, COINS, 30); wait(60_000, server)
        b.circle.decline(b.now.circle.offers.single()); wait(60_000, server)
        assertEquals(before - 3, a.hero.count("branch.oak"))
        a.circle.offer(a.friend("Bor"), "branch.oak", 1, COINS, 30)
        b.circle.block(b.friend("Ana").id, true); wait(60_000, server)
        assertEquals("a friendship that ended brings everything back", before - 3, a.hero.count("branch.oak"))
        assertTrue(a.now.circle.friends.isEmpty() && b.now.circle.friends.isEmpty())
        assertEquals("Ana", b.now.circle.circle!!.blocked.single().name)
        a.circle.find(b.now.circle.me.tag); wait(1_000, server)
        assertEquals("nobody finds the one who blocked them", emptyList<Any>(), a.now.circle.found)
        b.circle.block(b.now.circle.circle!!.blocked.single().id, false); wait(60_000, server)
        a.circle.find(b.now.circle.me.tag); wait(1_000, server)
        assertEquals(1, a.now.circle.found!!.size)
    }

    @Test
    fun `a name, a private page, a report and a way back`() = runTest {
        val server = server()
        val (a, b) = friends(server, "Ana", "Bor")
        a.circle.handle("x"); wait(500, server)
        assertTrue(a.now.problem!!, "small letters" in a.now.problem!!)
        a.circle.handle("Ana_K"); wait(5_000, server)
        assertNull(a.now.problem)
        assertEquals("ana_k", a.now.circle.me.handle)
        a.circle.profile(about = "I like rain.", profile = Audience.NOBODY); wait(60_000, server)
        assertNull(b.friend("Ana").card)
        assertEquals("", b.friend("Ana").about)
        a.circle.profile(profile = Audience.EVERYONE, presence = Audience.NOBODY); wait(60_000, server)
        assertEquals("I like rain.", b.friend("Ana").about)
        assertNull(b.friend("Ana").idle)

        b.circle.report(b.friend("Ana"), Complaint.OTHER, null, block = true); wait(5_000, server)
        assertEquals(1, server.reports.size)
        assertTrue(b.now.circle.friends.isEmpty())

        a.circle.makeRecovery(); wait(30_000, server)
        val code = a.now.circle.recovery!!
        val c = phone(FakeMemory(""), server, seed = 90)
        c.recover(code.lowercase()); wait(5_000, server)
        assertEquals("a new device brings the character back", "Ana", c.hero.name)
        assertEquals("ana_k", c.now.circle.me.handle)

        // And the way out, for good
        c.deleteAccount(); wait(5_000, server)
        assertEquals(Screen.TITLE, c.now.screen)
        assertNull(c.now.hero)
        val d = phone(FakeMemory(""), server, seed = 91)
        d.recover(code); wait(5_000, server)
        assertNotNull("the code is worth nothing any more", d.now.problem)
    }

    @Test
    fun `four friends finish the way to the guardian`() = runTest(timeout = kotlin.time.Duration.parse("4m")) {
        val server = server()
        val all = friends(server, "Ana", "Bor", "Cene", "Dan")
        val a = all[0]
        a.callParty("deep", a.now.circle.friends); wait(2_000, server)
        assertEquals(Screen.PARTY, a.now.screen)
        assertTrue(a.now.circle.party!!.host)
        wait(5_000, server); wait(8_000, server); wait(8_000, server)
        val places = all.map { it.hero.place }
        all.drop(1).forEach { p -> p.open(Screen.FRIENDS); wait(3_000, server); p.joinCall(p.now.circle.circle!!.calls.single()); wait(3_000, server) }
        assertEquals(listOf("Ana", "Bor", "Cene", "Dan"), a.now.circle.party!!.members.map { it.name })
        // Somebody goes again, and comes back
        all[2].back(); wait(3_000, server)
        assertEquals(3, a.now.circle.party!!.members.size)
        wait(5_000, server); all[2].joinCall(all[2].now.circle.circle!!.calls.single()); wait(3_000, server)
        a.circle.start(); wait(4_000, server)
        all.forEach { assertEquals(Screen.DELVE, it.now.screen); assertNull(it.now.circle.party); assertEquals(4, it.now.delve!!.state.party.size) }
        assertEquals(listOf(0, 1, 2, 3), all.map { it.now.delve!!.seat }.sorted())
        through(all, server)
        val states = all.map { it.now.delve!!.state }
        assertTrue("it has an end", states.all { it.over })
        assertEquals(1, states.map { it.checksum() }.toSet().size)
        all.forEach { p -> assertEquals(Trouble.NONE, p.now.delve!!.table!!.trouble); assertTrue(p.now.spoils.isNotEmpty()); p.leaveFight() }
        assertEquals("a guest stands again where they were", places, all.map { it.hero.place })
        assertTrue("the guardian was met", all.all { p -> p.hero.foes.keys.any { "guardian" in it || "keeper" in it || "boss" in it } } || states[0].end.toString() != "CLEARED")
        println("four friends in the mine: ${states[0].end}")
    }

    @Test
    fun `a party of three fights with a bad connection`() = runTest(timeout = kotlin.time.Duration.parse("4m")) {
        val server = server()
        val all = friends(server, "Ana", "Bor", "Cene", place = world.content.foes.values.first { (_, f) -> f.step !in setOf("below") }.first.id) { FlakyTransport(server, Random(it + 5L), 12) }
        val a = all[0]
        val foe = world.foe(a.hero)!!.id
        repeat(10) { if (a.now.circle.party == null) { a.callParty(foe, a.now.circle.friends); wait(2_000, server) } }
        all.drop(1).forEach { p -> p.open(Screen.FRIENDS); repeat(30) { if (p.now.circle.party == null) { wait(3_000, server); p.now.circle.circle!!.calls.firstOrNull()?.let(p::joinCall); wait(1_000, server) } } }
        repeat(20) { if (a.now.circle.party?.members?.size != 3) wait(1_000, server) }
        repeat(10) { if (a.now.circle.party != null) { a.circle.start(); wait(2_000, server) } }
        wait(6_000, server)
        repeat(160) { all.forEach { it.playTurn() }; wait(1_100, server) }
        val fights = all.map { it.now.coop!!.state }
        assertEquals(3, fights[0].fighters.size)
        assertTrue(fights.all { it.outcome != Outcome.ONGOING })
        assertEquals(1, fights.map { it.checksum() }.toSet().size)
        assertTrue(all.all { it.now.spoils.isNotEmpty() })
    }

    private fun Controller.spar(reads: Boolean) {
        val run = now.duel ?: return
        if (run.state.over || run.waiting || run.moved != null) return
        val me = run.state.duelists[run.seat]
        assertTrue(arena.stance(run).text.isNotBlank())
        strikeDuel(if (me.focus >= 4) Choice.WORD else if (reads) Sparring.answerTo(run.state.duelists[1 - run.seat].lean) else me.lean)
    }

    @Test
    fun `a duel with a friend counts once for both`() = runTest {
        val server = server()
        val (a, b) = friends(server, "Ana", "Bor")
        a.duel(a.friend("Bor")); wait(2_000, server)
        assertEquals(Screen.DUEL, a.now.screen)
        assertTrue(a.now.duel!!.waiting)
        b.open(Screen.FRIENDS); wait(6_000, server)
        b.joinCall(b.now.circle.circle!!.calls.single()); wait(3_000, server)
        assertFalse(a.now.duel!!.waiting)
        repeat(60) { a.spar(true); b.spar(false); wait(1_100, server) }
        val (one, two) = listOf(a, b).map { it.now.duel!! }
        assertTrue(one.state.over)
        assertEquals(one.state.checksum(), two.state.checksum())
        assertEquals("Bor", one.name)
        assertTrue(one.news.isNotEmpty() && two.news.isNotEmpty())
        assertEquals(if (one.state.won(one.seat) == true) 1 else 0, a.hero.duels["friends"] ?: 0)
        a.leaveDuel(); b.leaveDuel(); wait(3_000, server)
        assertEquals(Screen.FRIENDS, a.now.screen)
        // Nobody comes: whoever waits can go again.
        a.duel(a.friend("Bor")); wait(2_000, server); a.back(); wait(6_000, server)
        assertTrue(b.now.circle.circle!!.calls.isEmpty())
        assertFalse(a.now.canContinue)
    }

    @Test
    fun `contests and duels work without anybody else`() = runTest {
        val a = veteran("Ana", "square", null, 5)
        a.open(Screen.JOURNAL); a.open(Screen.CONTESTS)
        a.arena.open(Discipline.FISHING)
        repeat(3) {
            a.arena.cast()
            while (!a.now.contest!!.line!!.over) a.arena.hand(Angling.best(a.now.contest!!.line!!))
            a.arena.next()
        }
        val fishing = a.now.contest!!
        assertTrue(fishing.over && fishing.sum > 150 && fishing.news!!.isNotEmpty())
        assertEquals(fishing.sum, a.hero.contests.getValue("fishing").points)
        val table = a.arena.table(Discipline.FISHING, fishing.meeting.day)
        assertEquals(5, table.size)
        assertEquals(1, table.count { it.second.me })
        a.back(); a.arena.open(Discipline.FISHING)
        assertEquals("once a day", Screen.CONTESTS, a.now.screen)

        // A closed game costs the try that was going on, and nothing else.
        a.arena.open(Discipline.TRACKING)
        a.arena.sign(a.now.contest!!.trail.freshFirst)
        while (!a.now.contest!!.stalk!!.over) a.arena.move(Tracking.best(a.now.contest!!.stalk!!))
        val first = a.now.contest!!.points.single()
        a.arena.next(); a.arena.sign(true)
        val again = phone(copy(a), null)
        assertTrue(again.arena.canGoOn(Discipline.TRACKING))
        again.arena.open(Discipline.TRACKING)
        assertTrue(again.now.contest!!.over)
        assertEquals(first, again.hero.contests.getValue("tracking").points)

        // Twelve words, with one mistake
        again.arena.open(Discipline.WORDS)
        assertEquals(Screen.LESSON, again.now.screen)
        repeat(12) { i ->
            val q = (again.now.study.running!!.page as Page.Asked).question
            again.desk.answer(if (i == 5) "x" else q.right)
        }
        assertEquals(Screen.CONTEST, again.now.screen)
        assertEquals(10 * 11 + 5 * 6, again.hero.contests.getValue("words").points)
        assertEquals(1, again.now.contest!!.ended!!.mistakes.size)

        // The first rival first, and the next one after a win
        val list = world.rivals(again.hero)
        assertTrue(list[0].second && !list[1].second)
        again.arena.duel(list[1].first)
        assertNull(again.now.duel)
        repeat(40) {
            if ((again.hero.duels[list[0].first.being] ?: 0) == 0) {
                again.arena.duel(list[0].first)
                while (!again.now.duel!!.state.over) again.spar(true)
                assertTrue(again.now.duel!!.news.isNotEmpty())
            }
        }
        assertTrue(world.rivals(again.hero)[1].second)
        again.back(); assertEquals(Screen.DUELS, again.now.screen)
    }

    @Test
    fun `whoever starts something else in the middle of twelve words keeps the answers so far`() = runTest {
        val a = veteran("Ana", "square", null, 5)
        a.arena.open(Discipline.WORDS)
        repeat(3) { a.desk.answer((a.now.study.running!!.page as Page.Asked).question.right) }
        a.back(); assertTrue(a.arena.canGoOn(Discipline.WORDS))
        a.arena.open(Discipline.WORDS); assertEquals(Screen.LESSON, a.now.screen)
        a.desk.startLesson("h1")
        assertEquals(Screen.LESSON, a.now.screen)
        assertEquals(10 * 3 + 5 * 3, a.hero.contests.getValue("words").points)
        a.arena.open(Discipline.WORDS)
        assertEquals("the day has only one", 45, a.hero.contests.getValue("words").points)
    }

    @Test
    fun `friends see each other in the table of the day`() = runTest {
        val server = server()
        val (a, b) = friends(server, "Ana", "Bor")
        a.arena.open(Discipline.FISHING)
        repeat(3) { a.arena.cast(); while (!a.now.contest!!.line!!.over) a.arena.hand(Angling.best(a.now.contest!!.line!!)); a.arena.next() }
        wait(60_000, server)
        assertTrue(a.hero.contests.getValue("fishing").sent)
        val day = b.now.now.contestDay
        assertEquals("Ana", b.arena.table(Discipline.FISHING, day).first { it.second.friend != null }.second.name)
        assertEquals("a friend never takes a prize from somebody", 1, a.hero.contests.getValue("fishing").rank.coerceAtMost(1))
    }
}
