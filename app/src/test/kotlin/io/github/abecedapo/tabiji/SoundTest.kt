package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.Sound
import io.github.abecedapo.tabiji.game.calendarDay
import io.github.abecedapo.tabiji.game.heard
import io.github.abecedapo.tabiji.learn.DareLevel
import io.github.abecedapo.tabiji.world.DARES
import io.github.abecedapo.tabiji.world.dared
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is heard while the game is played. */
@OptIn(ExperimentalCoroutinesApi::class)
class SoundTest : Players() {
    /** Writes down every sound of a game, the way the screens listen to it. */
    private fun TestScope.listen(to: Controller): MutableList<Sound> {
        val all = mutableListOf<Sound>()
        backgroundScope.launch {
            var before = to.state.value
            to.state.collect { now -> heard(before, now).also { assertTrue("$it", it.size <= 2) }.let(all::addAll); before = now }
        }
        wait(10)
        return all
    }

    @Test
    fun `every sound is a file, and every file belongs to a sound`() {
        val files = File("src/main/assets/sounds").listFiles()!!.map { it.name }.toSet()
        assertEquals(Sound.entries.map { it.file }.toSet(), files)
        val code = File("../ui/src/commonMain/kotlin").walk().filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText().substringBefore("private val WEIGHT") }
        Sound.entries.forEach { assertTrue("nothing plays $it", "Sound.$it" in code) }
    }

    @Test
    fun `a fight can be heard`() = runTest {
        val a = phone(FakeMemory("Ana"), null).also { it.begin("Ana") }
        val all = listen(a)
        repeat(12) {
            a.practise(); wait(100)
            var turns = 0
            while (a.now.fight?.over == false && turns++ < 80) { a.playTurn(); wait(1500) }
            a.leaveFight(); wait(100)
        }
        assertTrue("something new was taught", Sound.NEW in all)
        assertTrue("$all", all.containsAll(listOf(Sound.HIT, Sound.BLOCK, Sound.HURT)))
        assertEquals("every fight ends with one of two melodies", 12, all.count { it == Sound.WIN || it == Sound.LOSE })
    }

    @Test
    fun `the way through the world can be heard`() = runTest {
        val a = veteran("Ana", "market", null, 4)
        wait(100)
        val all = listen(a)
        val there = world.reachable(a.hero).first()
        a.travel(there); wait(10)
        assertEquals(there, a.hero.place)
        assertTrue("$all", Sound.STEPS in all)
        all.clear()
        a.open(Screen.BAG); wait(10)
        assertEquals(listOf(Sound.PAGE), all)
        wait(60_000)
        assertEquals("nothing sounds by itself", listOf(Sound.PAGE), all)
    }

    @Test
    fun `daily quests count once, and end with a sound`() = runTest {
        val a = phone(FakeMemory("Ana"), null).also { it.begin("Ana") }
        a.desk.startLesson("h1"); a.run()
        val all = listen(a)
        val day = calendarDay(START + currentTime)
        // All of them right.
        a.desk.startDare(0, DareLevel.EASY); wait(10)
        val coins = a.hero.coins
        while (a.now.dare?.over == false) { a.desk.hideRow(); a.desk.answerDare(a.now.dare!!.now.question.right); wait(10) }
        assertEquals(true, world.dared(a.hero, 0, day))
        assertEquals(coins + DareLevel.EASY.coins, a.hero.coins)
        assertTrue("$all", Sound.RIGHT in all && Sound.DONE in all && Sound.WRONG !in all)
        a.desk.leaveDare(); wait(10)
        a.desk.startDare(0, DareLevel.HARD); wait(10)
        assertEquals("one try a day", null, a.now.dare)
        // All of them wrong.
        all.clear()
        a.desk.startDare(1, DareLevel.HARD); wait(10)
        assertNotNull(a.now.dare)
        a.desk.hideRow(); a.desk.answerDare("x"); wait(10); a.desk.nextDare(); wait(10)
        assertEquals(false, world.dared(a.hero, 1, day))
        assertTrue("$all", Sound.WRONG in all && Sound.LOSE in all)
        a.desk.leaveDare(); wait(10)
        // Whoever walks away in the middle has lost it, but looking at the first question costs nothing.
        a.desk.startDare(2, DareLevel.MEDIUM); a.desk.leaveDare()
        assertEquals(null, world.dared(a.hero, 2, day))
        a.desk.startDare(2, DareLevel.MEDIUM); a.desk.hideRow(); a.desk.answerDare(a.now.dare!!.now.question.right); a.desk.leaveDare()
        assertEquals(false, world.dared(a.hero, 2, day))
        wait(24 * 3_600_000L)
        assertTrue("tomorrow there are new ones", (0 until DARES).all { world.dared(a.hero, it, calendarDay(START + currentTime)) == null })
    }

    @Test
    fun `the volume is remembered`() = runTest {
        val memory = FakeMemory("Ana")
        val a = phone(memory, null)
        assertTrue(a.now.volume > 0)
        a.volume(0)
        assertEquals(0, phone(memory, null).now.volume)
        a.volume(500)
        assertEquals(100, phone(memory, null).now.volume)
        assertFalse(a.now.volume > 100)
    }
}
