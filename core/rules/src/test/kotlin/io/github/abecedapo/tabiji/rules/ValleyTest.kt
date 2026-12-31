package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValleyTest {
    @Test
    fun `patience wins an animal, and it remembers`() {
        fun tries(liked: Boolean, knows: Int): Double = (1L..2000).map { seed ->
            var memory = 0
            var n = 0
            val r = SeededRandom(seed)
            do {
                n++
                var t = Taming.start(seed * 31 + n, memory, liked)
                while (!t.over) t = t.answer(if (r.below(100) < knows) t.mood!!.right else Patience.entries[r.below(3)])
                memory = t.memory
            } while (!t.won && n < 60)
            n
        }.average()
        val table = listOf(100, 70, 0).associateWith { k -> tries(true, k) to tries(false, k) }
        println("tries until it comes along: $table")
        assertTrue("whoever looks closely needs one or two meetings", table.getValue(100).first <= 1.2 && table.getValue(100).second <= 2.0)
        assertTrue("whoever guesses needs many", table.getValue(0).first > 4 * table.getValue(100).first)
        val t = Taming.start(1, 0, true)
        assertTrue(Taming.start(1, 40, true).trust > t.trust)
        (1L..300).map { Taming.start(it, 0, false) }.forEach { s -> assertTrue(s.moods.windowed(3).none { it.distinct().size == 1 }) }
    }

    @Test
    fun `animals grow up slowly`() {
        assertEquals(1, Raising.level(0))
        (1 until Raising.MAX).forEach { assertTrue(Raising.start(it + 1) > Raising.start(it)); assertEquals(it, Raising.level(Raising.start(it + 1) - 1)) }
        println("work to level 5, 10 and 20: ${Raising.CHOICES.map(Raising::start)}")
    }
}
