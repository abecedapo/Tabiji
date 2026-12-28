package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FightTest {
    private fun play(seed: Long, players: Int, pick: (FightState, Int) -> Choice): FightState {
        var state = Fight.start(seed, players)
        while (!state.over) {
            state = Fight.resolve(state, state.activeSeats.associateWith { pick(state, it) }).state
        }
        return state
    }

    /** Someone who reads the intent and talks to their friend. */
    private fun careful(state: FightState, seat: Int): Choice {
        val me = state.fighters[seat]
        val intent = state.intent
        if (intent is Intent.Heavy) return Choice.entries.first { it.braces == intent.direction }
        if (Choice.POTION in Fight.choicesFor(state, seat) && me.hp <= 24) return Choice.POTION
        if (intent == Intent.Harden) return Choice.BREAK
        return Choice.ATTACK
    }

    private fun winRate(players: Int, pick: (FightState, Int) -> Choice): Int {
        val n = 4000
        return (1..n).count { play(it * 7919L, players, pick).outcome == Outcome.WON } * 100 / n
    }

    @Test
    fun `same seed and choices give the same fight`() {
        repeat(500) { n ->
            val a = Random(n.toLong())
            val b = Random(n.toLong())
            val pick = { r: Random -> { s: FightState, seat: Int -> Fight.choicesFor(s, seat).let { it[r.nextInt(it.size)] } } }
            assertEquals(play(n.toLong(), 1 + n % 4, pick(a)).checksum(), play(n.toLong(), 1 + n % 4, pick(b)).checksum())
        }
    }

    @Test
    fun `a known fight never changes without a new rules version`() {
        val end = play(20261228L, 2, ::careful)
        assertEquals("version 2", 2, RULES_VERSION)
        assertEquals(KNOWN, "${end.outcome} ${end.round} ${end.checksum()}")
    }

    @Test
    fun `order of arrival does not matter`() {
        val start = Fight.start(5, 2)
        val one = linkedMapOf(0 to Choice.ATTACK, 1 to Choice.BREAK)
        val two = linkedMapOf(1 to Choice.BREAK, 0 to Choice.ATTACK)
        assertEquals(Fight.resolve(start, one), Fight.resolve(start, two))
    }

    @Test
    fun `fights always end within ten rounds`() {
        repeat(2000) { n ->
            val r = Random(n.toLong())
            val end = play(n.toLong(), 1 + n % 4) { s, seat -> Fight.choicesFor(s, seat).let { it[r.nextInt(it.size)] } }
            assertTrue(end.over && end.round <= Fight.LAST_ROUND)
        }
    }

    @Test
    fun `heavy blows come every third round and only one phone shows the word`() {
        var state = Fight.start(11, 2)
        val seats = mutableListOf<Int>()
        while (!state.over) {
            val intent = state.intent
            assertEquals(state.round % 3 == 0, intent is Intent.Heavy)
            if (intent is Intent.Heavy) seats += intent.wordSeat
            state = Fight.resolve(state, state.activeSeats.associateWith { careful(state, it) }).state
        }
        assertTrue("both phones get a turn with the word: $seats", seats.toSet().size == 2)
    }

    @Test
    fun `a fallen fighter does not hold up the round`() {
        val start = Fight.start(3, 2)
        val state = start.copy(fighters = listOf(start.fighters[0], start.fighters[1].copy(hp = 0)))
        assertTrue(Fight.isComplete(state, mapOf(0 to Choice.GUARD)))
        assertTrue(Fight.choicesFor(state, 1).isEmpty())
    }

    @Test
    fun `an impossible choice counts as a guard`() {
        val start = Fight.start(8, 1)
        assertEquals(
            Fight.resolve(start, mapOf(0 to Choice.GUARD)),
            Fight.resolve(start, mapOf(0 to Choice.BRACE_LEFT)),
        )
    }

    @Test
    fun `checksum notices a single lost hit point`() {
        val s = Fight.start(1, 2)
        val changed = s.copy(fighters = listOf(s.fighters[0].copy(hp = 59), s.fighters[1]))
        assertNotEquals(s.checksum(), changed.checksum())
    }

    @Test
    fun `strength, protection and difficulty change a fight, and nothing can break it`() {
        fun rate(l: Loadout) = (1..2000).count { n ->
            var s = Fight.start(n * 7919L, listOf(l))
            while (!s.over) s = Fight.resolve(s, mapOf(0 to careful(s, 0))).state
            s.outcome == Outcome.WON
        } / 20
        val plain = rate(Loadout())
        assertTrue(rate(Loadout(attack = 28)) > plain && rate(Loadout(defense = 40, health = 80)) > plain)
        assertTrue(rate(Loadout(taken = 75)) > plain && rate(Loadout(taken = 125)) < plain)
        val broken = Fight.start(1, listOf(Loadout(-5, -5, -5, 900, -1, 0, 99, 0))).fighters[0]
        assertEquals(Loadout(1, 1, 0, 75, 10, 1, 5, 50), broken.loadout)
        assertEquals(5, broken.potions)
    }

    /** Same person, but the one with the word never says it out loud. */
    private fun silent(state: FightState, seat: Int): Choice {
        val intent = state.intent
        if (intent !is Intent.Heavy || intent.wordSeat == seat) return careful(state, seat)
        val braces = Choice.entries.filter { it.braces != null }
        return braces[((state.randomState ushr 8) % 3).toInt()]
    }

    @Test
    fun `reading and talking wins, mashing attack mostly does not`() {
        for (players in 1..4) {
            val careful = winRate(players, ::careful)
            val silent = winRate(players, ::silent)
            val mash = winRate(players) { s, seat ->
                if (Choice.ATTACK in Fight.choicesFor(s, seat)) Choice.ATTACK else Choice.GUARD
            }
            println("players=$players careful=$careful% silent=$silent% mash=$mash%")
            assertTrue("careful wins often: $careful", careful in 72..95)
            assertTrue("mashing is worse: $careful vs $mash", careful - mash >= 20)
            if (players > 1) assertTrue("talking pays off: $careful vs $silent", careful - silent >= 25)
        }
    }

    private companion object {
        const val KNOWN = "WON 10 073fb978679caf04"
    }
}
