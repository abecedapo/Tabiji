package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.FileStore
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.session.FlakyTransport
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.session.myChoice
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.World
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Random

class FakeMemory(override var name: String) : Memory {
    val texts = mutableMapOf<String, String>()
    override var identity: Identity? = null
    override var session: SessionInfo? = null
    override var taught = false
    override fun read(key: String) = texts[key]
    override fun write(key: String, text: String?) { if (text == null) texts.remove(key) else texts[key] = text }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ControllerTest {
    private val world = World(Content.load())

    private fun TestScope.phone(memory: FakeMemory, server: GameServer?, seed: Long = 42L) =
        Controller(memory, server, backgroundScope, StandardTestDispatcher(testScheduler), world, { START + currentTime }) { seed }.also { memories[it] = memory }

    private fun TestScope.wait(ms: Long) { advanceTimeBy(ms); runCurrent() }

    /** The clock of the in-memory server follows the test clock. */
    private fun TestScope.wait(ms: Long, server: InMemoryServer) { server.nowSeconds += ms / 1000; wait(ms) }

    private fun Controller.begin(name: String, style: Style = Style.BLADE) = create(name, Look(), style, Difficulty.NORMAL, Reading.NEW)
    private val Controller.now: GameState get() = state.value
    private val Controller.hero get() = state.value.hero!!

    private fun sensible(f: FightState, seat: Int): Choice {
        val i = f.intent
        val options = Fight.choicesFor(f, seat)
        return when {
            i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
            Choice.POTION in options && f.fighters[seat].hp < 26 -> Choice.POTION
            i == Intent.Harden -> Choice.BREAK
            else -> Choice.ATTACK
        }
    }

    private fun Controller.playTurn() {
        now.practice?.let { if (!it.state.over) choose(sensible(it.state, 0)) }
        val coop = now.coop ?: return
        if (!coop.playing || coop.myChoice != null || coop.fight.over || !coop.fight.fighters[coop.info.seat].standing) return
        choose(sensible(coop.fight, coop.info.seat))
    }

    private fun List<Controller>.fight(scope: TestScope) = repeat(60) { forEach { it.playTurn() }; scope.wait(1100) }

    private suspend fun TestScope.pair(server: InMemoryServer, one: GameServer = server, two: GameServer = server): List<Controller> {
        val a = phone(FakeMemory("Ana"), one)
        val b = phone(FakeMemory("Bor"), two, seed = 7)
        a.begin("Ana"); b.begin("Bor", Style.BOW)
        a.inviteFriend(); wait(100)
        b.acceptFriend(a.now.friend.code!!.lowercase()); wait(10_000, server)
        return listOf(a, b)
    }

    @Test
    fun `two players meet, share a task and see each other`() = runTest {
        val server = InMemoryServer()
        val (a, b) = pair(server)
        assertEquals("Bor", a.hero.friend!!.name)
        assertEquals("Ana", b.hero.friend!!.name)
        assertTrue(a.now.friendHere && b.now.friendHere)
        assertNull(a.now.friend.code)
        a.approach("haru"); a.answer(1); a.answer(0); a.answer(1); a.answer(0)
        assertTrue("boar.elder" in a.hero.doneSteps)
        wait(10_000, server)
        assertEquals("Ana", b.hero.done.first { it.step == "boar.elder" }.by)
        a.travel("forge"); wait(10_000, server)
        assertEquals("forge", b.now.friend.letter!!.friend.place)
        assertFalse(b.now.friendHere)
        b.setVisible(false); wait(60_000, server)
        assertFalse("someone who put the game away is not there", a.now.friendAwake)
    }

    /** Goes where the story needs somebody and does what it asks for, with taps only. */
    private fun Controller.follow(random: Random) {
        val now = state.value
        val hero = now.hero ?: return
        if (now.screen == Screen.LOBBY || now.screen == Screen.FIGHT) return
        world.waiting(hero, now.friend.gifts).firstOrNull()?.let { unwrap(it) }
        now.talk?.let { t ->
            val replies = world.view(hero, t, now.now).replies
            return answer(replies[random.nextInt(replies.size)].index)
        }
        if (now.screen == Screen.SHOP) return open(Screen.WORLD)
        world.decision(hero)?.let { step ->
            val theirs = now.friend.letter?.votes?.firstOrNull { it.step == step.id }?.option
            if (hero.votes[step.id]?.option != (theirs ?: "promise")) return decide(step.id, theirs ?: "promise")
        }
        when (random.nextInt(5)) {
            0 -> search()
            1 -> world.beings(hero).let { if (it.isNotEmpty()) approach(it[random.nextInt(it.size)].id) }
            2 -> if (world.foe(hero) != null) { if (hero.friend != null && now.friendAwake) fightTogether() else fightAlone() } else if (now.friend.letter?.callsTo != null) answerCall()
            3 -> if (hero.friend != null && hero.count("berries") > 5) give("berries", 1, "for you")
            else -> {
                val goal = world.quests(hero).mapNotNull { it.current?.place }.filter { it in world.reachable(hero) }
                val paths = world.paths(hero).filter { it.open }.map { it.place.id }
                val to = if (goal.isNotEmpty() && random.nextInt(3) > 0) goal[random.nextInt(goal.size)] else paths[random.nextInt(paths.size)]
                travel(to)
            }
        }
    }

    @Test
    fun `two players finish the whole chapter together on a bad connection`() {
        val together = (0 until 6).sumOf { chapter(it * 100L) }
        assertTrue("they never fought together", together > 5)
    }

    private fun chapter(seed: Long): Int {
        var together = 0
        runTest {
        val server = InMemoryServer()
        val lines = List(2) { FlakyTransport(server, Random(seed + it + 1), 12) }
        val pair = pair(server)
        val (a, b) = pair
        // The bad connection begins once they have met.
        val random = Random(seed + 5)
        val phones = listOf(phone(copy(a), lines[0], seed), phone(copy(b), lines[1], seed + 9))
        pair.forEach { it.setVisible(false) }
        val story = world.content.quests.getValue("boar").steps.map { it.id }
        var steps = 0
        while (phones.any { !it.hero.doneSteps.containsAll(story) } && steps++ < 6000) {
            phones.forEach { p ->
                p.follow(random)
                if (p.now.screen == Screen.FIGHT) {
                    p.playTurn()
                    val over = p.now.practice?.state?.over ?: p.now.coop?.fight?.over
                    if (over == true) {
                        if (p.now.coop != null) together++
                        p.leaveFight()
                    }
                }
            }
            wait(1000, server)
        }
        phones.forEach { assertTrue("stuck at ${it.hero.place}: ${world.quests(it.hero).mapNotNull { q -> q.current?.id }}", it.hero.doneSteps.containsAll(story)) }
        assertEquals(phones[0].hero.choices, phones[1].hero.choices)
        println("chapter finished after ${steps / 60} minutes, $together endings of shared fights")
        }
        return together
    }

    private val memories = mutableMapOf<Controller, FakeMemory>()
    private fun copy(from: Controller): FakeMemory = memories.getValue(from)

    @Test
    fun `friends fight side by side with their own strength and both are paid once`() = runTest {
        val server = InMemoryServer()
        val pair = pair(server)
        val (a, b) = pair
        listOf(a, b).forEach { p ->
            // Straight to the clearing, as if the first tasks were done.
            val memory = copy(p)
            val done = world.content.quests.getValue("boar").steps.take(4).map { io.github.abecedapo.tabiji.world.Done(it.id, sent = true) }
            memory.write(Memory.HERO, io.github.abecedapo.tabiji.world.Saves.write(p.hero.copy(place = if (p === a) "clearing" else "square", known = p.hero.known + "clearing", done = p.hero.done.map { it.copy(sent = true) } + done, bag = mapOf("remedy" to 5))))
        }
        pair.forEach { it.setVisible(false) }
        val (c, d) = listOf(phone(copy(a), server), phone(copy(b), server, 9))
        wait(9000, server)
        c.fightTogether(); wait(2000, server)
        assertEquals(Screen.LOBBY, c.now.screen)
        wait(9000, server)
        assertEquals("boar", d.now.friend.letter!!.callsTo)
        d.answerCall(); wait(3000, server)
        assertEquals(Screen.FIGHT, c.now.screen)
        assertEquals(Screen.FIGHT, d.now.screen)
        assertEquals("clearing", d.hero.place)
        assertEquals("each brings their own strength", world.loadout(d.hero).critical, c.now.coop!!.fight.fighters[1].loadout.critical)
        listOf(c, d).fight(this)
        assertEquals(c.now.coop!!.fight.checksum(), d.now.coop!!.fight.checksum())
        assertEquals(Trouble.NONE, c.now.coop!!.trouble)
        listOf(c, d).forEach { p ->
            val me = p.now.coop!!.let { it.fight.fighters[it.info.seat] }
            assertEquals("used remedies are gone", 5 - (me.loadout.potions - me.potions), p.hero.count("remedy"))
            assertTrue(p.now.spoils.isNotEmpty())
            val xp = p.hero.xp
            p.leaveFight(); wait(5000, server)
            assertEquals(xp, p.hero.xp)
            assertEquals(Screen.WORLD, p.now.screen)
            assertFalse(p.now.canContinue)
        }
    }

    @Test
    fun `a shared fight survives a closed app`() = runTest {
        val server = InMemoryServer()
        val memory = FakeMemory("Ana")
        val a = phone(memory, server)
        val b = phone(FakeMemory("Bor"), server)
        a.invite(); wait(10)
        b.join(a.now.coop!!.info.code.lowercase()); wait(2500)
        assertEquals(Screen.FIGHT, a.now.screen)
        repeat(2) { a.playTurn(); b.playTurn(); wait(2500) }
        val before = a.now.coop!!.fight
        a.setVisible(false)

        val again = phone(memory, server)
        assertTrue(again.now.canContinue)
        again.resume(); wait(2500)
        assertEquals(before.checksum(), again.now.coop!!.fight.checksum())
        assertEquals(Screen.FIGHT, again.now.screen)
        listOf(again, b).fight(this)
        assertTrue(again.now.coop!!.fight.over)
        assertTrue("practice pays nothing", again.now.spoils.isEmpty())
    }

    @Test
    fun `gifts travel even when the giver goes offline first`() = runTest {
        val server = InMemoryServer()
        val line = FlakyTransport(server, Random(1), 0)
        val (a, b) = pair(server, one = line)
        line.offline = true
        a.give("remedy", 2, "for the boar")
        assertEquals(0, a.hero.count("remedy"))
        wait(9000, server)
        assertEquals(1, a.hero.outbox.size)
        assertFalse(a.now.friend.connected)
        line.offline = false
        wait(20_000, server)
        assertTrue(a.hero.outbox.isEmpty())
        val gift = world.waiting(b.hero, b.now.friend.gifts).single()
        b.unwrap(gift); b.unwrap(gift)
        assertEquals(4, b.hero.count("remedy"))
        wait(12_000, server)
        assertTrue("the giver sees that it was opened", a.now.friend.gifts.single().taken)
        b.leaveFriend(); wait(12_000, server)
        assertNull(a.hero.friend)
        assertNull(b.hero.friend)
    }

    @Test
    fun `a character moves to a second device and back`() = runTest {
        val server = InMemoryServer()
        val phone = phone(FakeMemory("Ana"), server)
        phone.begin("Ana"); wait(30_000, server)
        phone.inviteDevice(); wait(100)
        val computer = phone(FakeMemory(""), server)
        computer.claim(phone.now.deviceCode!!); wait(1000)
        assertEquals(phone.hero, computer.hero)
        phone.setVisible(false)
        computer.approach("haru"); computer.answer(1); wait(1000)
        computer.search(); computer.answer(0); computer.answer(1); computer.answer(0)
        computer.setVisible(false); wait(1000)
        phone.setVisible(true); wait(1000)
        assertEquals("the phone continues where the computer stopped", computer.hero, phone.hero)
    }

    @Test
    fun `two devices that both played on ask which game to keep`() = runTest {
        val server = InMemoryServer()
        val line = FlakyTransport(server, Random(1), 0)
        val phone = phone(FakeMemory("Ana"), line)
        phone.begin("Ana"); wait(30_000, server)
        phone.inviteDevice(); wait(100)
        val computer = phone(FakeMemory(""), server)
        computer.claim(phone.now.deviceCode!!); wait(1000)
        line.offline = true
        phone.travel("market"); wait(5000, server)
        computer.travel("forge"); wait(40_000, server)
        line.offline = false
        wait(60_000, server)
        val conflict = phone.now.conflict
        assertNotNull(conflict)
        assertTrue("Forge" in conflict!!.there && "Market" in conflict.here)
        phone.solve(mine = false); wait(1000)
        assertEquals("forge", phone.hero.place)
        assertNull(phone.now.conflict)

        // The other way round: this device wins, and the server takes its save.
        line.offline = true
        phone.travel("square"); phone.travel("riverbank"); wait(5000, server)
        computer.travel("square"); wait(40_000, server)
        line.offline = false; wait(60_000, server)
        phone.solve(mine = true); wait(1000)
        assertEquals("riverbank", phone.hero.place)
        assertTrue("Riverbank" in server.getSave(copy(phone).identity!!, 0)!!.label)
    }

    @Test
    fun `restore points go back, but never past a gift`() = runTest {
        val server = InMemoryServer()
        val (a, _) = pair(server)
        a.savePoint(1)
        a.travel("market")
        assertTrue(a.canRestore(a.now.points[1]!!, a.hero))
        a.restore(1)
        assertEquals("square", a.hero.place)
        a.give("remedy", 1, "")
        assertFalse(a.canRestore(a.now.points[1]!!, a.hero))
        val before = a.hero
        a.restore(1)
        assertEquals(before, a.hero)
        assertEquals("points survive a restart", a.now.points, phone(copy(a), null).now.points)
    }

    @Test
    fun `everything is saved after each action and works without a server`() = runTest {
        val memory = FakeMemory("")
        val a = phone(memory, null)
        assertEquals(Screen.TITLE, a.now.screen)
        a.begin("Ana")
        a.approach("haru")
        repeat(4) { a.answer(1.coerceAtMost(world.view(a.hero, a.now.talk!!, a.now.now).replies.lastIndex)) }
        a.travel("forge")
        val again = phone(memory, null)
        assertEquals(a.hero, again.hero)
        assertEquals(Screen.WORLD, again.now.screen)
        assertFalse(again.now.online)
        a.startAgain()
        assertEquals(Screen.TITLE, a.now.screen)
        assertNull(phone(memory, null).now.hero)
    }

    @Test
    fun `running away costs only what was drunk`() = runTest {
        val a = phone(FakeMemory("Ana"), null)
        a.begin("Ana")
        val before = a.hero
        a.practise()
        assertFalse(a.now.counts)
        a.leaveFight()
        assertEquals(before, a.hero)
        assertEquals(Screen.MORE, a.now.screen)
    }

    @Test
    fun `problems are explained and nothing hangs`() = runTest {
        val server = InMemoryServer()
        val a = phone(FakeMemory("Ana"), server)
        a.join("NOPE22"); wait(10)
        assertNotNull(a.now.problem)
        assertFalse(a.now.busy)
        a.open(Screen.TITLE)
        assertNull(a.now.problem)
        a.begin("Ana")
        a.inviteFriend(); wait(100)
        a.acceptFriend(a.now.friend.code!!); wait(100)
        assertTrue("own code" in a.now.problem!!)
    }

    @Test
    fun `explanations end after two rounds and return only when asked for`() = runTest {
        val memory = FakeMemory("Ana")
        val a = phone(memory, null)
        a.practise()
        assertTrue(a.now.help)
        repeat(3) { a.choose(Fight.choicesFor(a.now.practice!!.state, 0).last()) }
        assertFalse(a.now.help)
        assertFalse(phone(memory, null).now.help)
        a.toggleHelp()
        assertTrue(a.now.help)
    }

    @Test
    fun `a damaged file falls back to the version before it`() {
        val folder = Files.createTempDirectory("store").toFile()
        val store = FileStore(folder)
        assertNull(store.read("hero"))
        store.write("hero", "one"); store.write("hero", "two")
        assertEquals("two", FileStore(folder).read("hero"))
        assertEquals("one", store.older("hero"))
        File(folder, "hero.json").writeText("")
        assertEquals("one", store.read("hero"))
        store.write("hero", null)
        assertNull(store.read("hero"))
    }

    private companion object {
        const val START = 1_798_500_000_000L - 1_798_500_000_000L % Moment.DAY
    }
}
