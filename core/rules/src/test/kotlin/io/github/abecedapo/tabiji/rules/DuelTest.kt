package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuelTest {
    private fun play(seed: Long, a: Sparring, b: Sparring): DuelState {
        var s = Duel.start(seed)
        val heads = List(2) { SeededRandom(seed * 31 + it) }
        while (!s.over) s = Duel.resolve(s, mapOf(0 to a.move(s, 0, heads[0]), 1 to b.move(s, 1, heads[1]))).state
        return s
    }

    /** Of 100 decided duels, how many the first one wins. */
    private fun share(a: Sparring, b: Sparring): Int {
        val ends = (1..4000L).map { play(it * 7919, a, b).end }
        return ends.count { it == DuelEnd.FIRST } * 100 / ends.count { it != DuelEnd.DRAW }
    }

    private val even = Sparring(listOf(3, 3, 3, 1), reads = 0)

    @Test
    fun `whoever reads wins more often, and nobody wins by one trick`() {
        val reader = share(even.copy(reads = 60), even)
        println("duel: a reader wins $reader%, two who read ${share(even.copy(reads = 60), even.copy(reads = 60))}%")
        assertTrue("reading pays off without deciding everything: $reader", reader in 60..85)
        // The same move again and again loses against somebody who notices.
        Duel.LEANS.forEachIndexed { i, m ->
            val stubborn = Sparring(List(4) { if (it == i) 1 else 0 }, reads = 0, leans = 0)
            val answer = Sparring.answerTo(m).let { a -> Sparring(List(4) { if (it == Duel.MOVES.indexOf(a)) 1 else 0 }, reads = 0, leans = 0) }
            val lost = share(answer, stubborn)
            println("duel: $m only is beaten by ${Sparring.answerTo(m)} in $lost%")
            assertTrue("$m has an answer: $lost", lost >= 80)
        }
        assertTrue("both seats are equal", share(even, even) in 46..54)
    }

    @Test
    fun `duels end, stay in bounds and are the same on two devices`() {
        val rounds = mutableListOf<Int>()
        for (seed in 1..3000L) {
            var a = Duel.start(seed)
            var b = Duel.start(seed)
            val head = SeededRandom(seed)
            while (!a.over) {
                val moves = (0..1).associateWith { Duel.choices(a, it).let { c -> c[head.below(c.size)] } }
                val r = Duel.resolve(a, moves)
                a = r.state
                b = Duel.resolve(b, moves.entries.reversed().associate { it.key to it.value }).state
                assertEquals(a.checksum(), b.checksum())
                assertTrue(a.duelists.all { it.hp in 0..it.maxHp && it.focus in 0..Duel.FOCUS })
                assertTrue(r.sides.all { it.dealt >= 0 })
            }
            rounds += a.round - 1
        }
        println("duel: ${rounds.average().toInt()} rounds on average, longest ${rounds.max()}")
        assertTrue(rounds.average() in 6.0..15.0)
        assertTrue(rounds.max() <= Duel.ROUNDS)
        assertNotEquals(Duel.start(1).checksum(), Duel.start(2).checksum())
    }

    @Test
    fun `missing and impossible moves do no harm`() {
        val s = Duel.start(5)
        assertEquals(Choice.GUARD, Duel.resolve(s, emptyMap()).sides[0].move)
        assertEquals("a word needs focus", Choice.ATTACK, Duel.resolve(s, mapOf(0 to Choice.WORD)).sides[0].move)
        assertEquals(Choice.GUARD, Duel.resolve(s, mapOf(1 to Choice.BRACE_LEFT)).sides[1].move)
    }

    // ---- Contests

    private val fish = listOf(Temper(1, "rwws", 2), Temper(2, "wrws", 2), Temper(3, "wrsw", 3))
    private val beasts = listOf(Beast("hare", 60, 130, 90, 5), Beast("deer", 110, 90, 90, 6))

    @Test
    fun `contests are the same for everyone, and skill shows`() {
        Discipline.entries.forEach { d ->
            assertEquals(Contest.seed(20_000, d, 0), Contest.seed(20_000, d, 0))
            assertNotEquals(Contest.seed(20_000, d, 0), Contest.seed(20_001, d, 0))
            val marks = listOf(35, 60, 85).map { skill -> (1..600L).map { Contest.villager(20_000 + it, 0, d, skill, fish, beasts) }.average().toInt() }
            println("contest ${d.id}: $marks")
            assertEquals("better people get more in ${d.id}", marks.sorted(), marks)
            assertTrue("${d.id} spreads people out: $marks", marks[2] - marks[0] >= 30)
        }
        assertEquals(180, Contest.points(List(12) { true }))
        assertEquals(0, Contest.points(List(12) { false }))
        assertTrue(Contest.points(List(12) { it < 6 }) > Contest.points(List(12) { it % 2 == 0 }))
    }
}
