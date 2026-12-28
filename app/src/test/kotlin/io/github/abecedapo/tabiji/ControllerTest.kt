package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.session.FlakyTransport
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.SessionTransport
import io.github.abecedapo.tabiji.session.Trouble
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FakeMemory(override var name: String) : Memory {
    override var identity: Identity? = null
    override var session: SessionInfo? = null
    override var taught = false
}

@OptIn(ExperimentalCoroutinesApi::class)
class ControllerTest {
    private fun TestScope.phone(memory: Memory, transport: SessionTransport?) =
        Controller(memory, transport, backgroundScope, StandardTestDispatcher(testScheduler)) { 42L }

    private fun TestScope.wait(ms: Long) { advanceTimeBy(ms); runCurrent() }

    private fun Controller.playTurn() {
        val coop = state.value.coop ?: return
        if (!coop.playing || coop.myChoice != null) return
        Fight.choicesFor(coop.fight, coop.info.seat).firstOrNull()?.let(::choose)
    }

    @Test
    fun `two phones invite, join, play and agree`() = runTest {
        val server = InMemoryServer()
        val a = phone(FakeMemory("Ana"), server)
        val b = phone(FakeMemory("Bor"), server)
        a.invite(); wait(10)
        assertEquals(Screen.LOBBY, a.state.value.screen)
        b.join(a.state.value.coop!!.info.code.lowercase()); wait(2500)
        assertEquals(Screen.FIGHT, a.state.value.screen)
        assertEquals(Screen.FIGHT, b.state.value.screen)
        repeat(60) { a.playTurn(); b.playTurn(); wait(1100) }
        val (one, two) = a.state.value.coop!! to b.state.value.coop!!
        assertTrue(one.fight.over)
        assertEquals(one.fight.checksum(), two.fight.checksum())
        assertEquals(Trouble.NONE, one.trouble)
    }

    @Test
    fun `an app that was closed continues the same fight`() = runTest {
        val server = InMemoryServer()
        val memory = FakeMemory("Ana")
        val a = phone(memory, server)
        val b = phone(FakeMemory("Bor"), server)
        a.invite(); wait(10)
        b.join(a.state.value.coop!!.info.code); wait(2500)
        repeat(2) { a.playTurn(); b.playTurn(); wait(2500) }
        val before = a.state.value.coop!!.fight
        a.setVisible(false)

        val again = phone(memory, server)
        assertTrue(again.state.value.canContinue)
        again.resume(); wait(2500)
        assertEquals(before.checksum(), again.state.value.coop!!.fight.checksum())
        assertEquals(Screen.FIGHT, again.state.value.screen)
    }

    @Test
    fun `problems are explained and nothing hangs`() = runTest {
        val server = InMemoryServer()
        val line = FlakyTransport(server, Random(1), 0)
        val a = phone(FakeMemory("Ana"), line)
        a.join("NOPE22"); wait(10)
        assertNotNull(a.state.value.problem)
        assertFalse(a.state.value.busy)
        a.open(Screen.HOME)
        assertNull(a.state.value.problem)
    }

    @Test
    fun `practice needs no server`() = runTest {
        val a = phone(FakeMemory(""), null)
        assertFalse(a.state.value.online)
        a.practise()
        while (!a.state.value.practice!!.state.over) a.choose(Fight.choicesFor(a.state.value.practice!!.state, 0).first())
        assertTrue(a.state.value.practice!!.results.isNotEmpty())
    }

    @Test
    fun `explanations end after two rounds and return only when asked for`() = runTest {
        val memory = FakeMemory("Ana")
        val a = phone(memory, null)
        a.practise()
        assertTrue(a.state.value.help)
        repeat(3) { a.choose(Fight.choicesFor(a.state.value.practice!!.state, 0).last()) }
        assertFalse(a.state.value.help)
        assertFalse(phone(memory, null).state.value.help)
        a.toggleHelp()
        assertTrue(a.state.value.help)
    }
}
