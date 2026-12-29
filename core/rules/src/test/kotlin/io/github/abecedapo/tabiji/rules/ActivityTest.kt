package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ActivityTest {
    private val rhythms = listOf("wrw", "wrsw", "rwswr", "rrwsw", "rswrrw")

    private fun land(seed: Long, strength: Int, tackle: Tackle, hand: (Line) -> Hand): Line {
        var line = Angling.hooked(seed, Temper(strength, rhythms[strength - 1], 3), tackle)
        while (!line.over) line = Angling.answer(line, hand(line))
        return line
    }

    private fun rate(strength: Int, tackle: Tackle, hand: (Line) -> Hand) = (1..3000).count { land(it * 7919L, strength, tackle, hand).end == LineEnd.LANDED } / 30

    @Test
    fun `reading the fish lands it, only pulling does not`() {
        for (s in 1..5) {
            val calm = rate(s, Tackle(1, 1), Angling::best)
            val good = rate(s, Tackle(3, 6), Angling::best)
            val pull = rate(s, Tackle(1, 1)) { Hand.PULL }
            val blind = rate(s, Tackle(1, 1)) { l -> if (l.tension > 60) Hand.GIVE else Hand.PULL }
            println("strength $s: calm $calm%, good rod $good%, only pulling $pull%, only watching the line $blind%, ${(1..500).sumOf { land(it * 7L, s, Tackle(), Angling::best).turn } / 500} turns")
            assertTrue(calm >= 85 && good >= calm - 3)
            if (s >= 2) assertTrue("pulling is not enough: $pull", pull <= 55)
            if (s >= 4) assertTrue("the line alone is not enough: $blind and $calm", calm - blind >= 25)
        }
    }

    @Test
    fun `a line always ends, whatever the hands do`() {
        repeat(5000) { n ->
            val r = Random(n.toLong())
            var line = Angling.hooked(n * 31L, Temper(1 + n % 5, rhythms[n % 5], 3), Tackle(1 + n % 5, 1 + n % 12))
            while (!line.over) line = Angling.answer(line, Hand.entries[r.nextInt(3)]).also { assertTrue(it.tension in 0..100 && it.turn < 400) }
        }
        var stubborn = 0
        repeat(500) { n -> stubborn = maxOf(stubborn, land(n * 17L, 5, Tackle(), Angling::best).turn) }
        println("longest calm fight: $stubborn turns")
        assertTrue(stubborn <= 40)
    }

    @Test
    fun `the bite is the last sign and false signs come first`() {
        repeat(1000) { n ->
            val signs = Angling.signals(n * 7L, Temper(3, "wrs", 3))
            assertEquals(Signal.QUIET, signs.first())
            assertEquals(listOf(signs.size - 1), signs.indices.filter { signs[it] == Signal.BITE })
            assertTrue(signs.count { it == Signal.NIBBLE } <= 3 && signs.size <= 9)
        }
        assertEquals("the same cast twice", Angling.signals(5, Temper(3, "wrs", 3)), Angling.signals(5, Temper(3, "wrs", 3)))
        assertTrue((1..5).all { Temper(it, "w", 1).window(1) in 900..1700 })
    }

    @Test
    fun `skills grow step by step`() {
        assertEquals(listOf(0, 40, 100, 180, 280), (1..5).map(Skill::start))
        assertEquals(listOf(1, 1, 2, 2, 3), listOf(0, 39, 40, 99, 100).map(Skill::level))
        assertEquals(Skill.MAX, Skill.level(1_000_000))
        assertEquals(10 to 60, Skill.progress(50))
    }

    @Test
    fun `steady hands make normal things, skill and courage make better ones`() {
        fun tally(skill: Int, bold: Int, hard: Int = 1): Map<Quality, Int> = (1..4000).map { n ->
            val r = SeededRandom(n * 31L)
            Bench.quality(Bench.head(skill, hard) + (1..Bench.STAGES).sumOf { if (it > bold) 1 else if (r.below(100) < Bench.chance(skill, hard)) 2 else 0 as Int }, Quality.MASTER)
        }.groupingBy { it }.eachCount().mapValues { it.value / 40 }
        for (skill in listOf(1, 4, 7, 10)) println("skill $skill: " + (0..3).joinToString { "bold $it ${tally(skill, it).toSortedMap()}" })
        assertEquals(mapOf(Quality.NORMAL to 100), tally(1, 0))
        assertEquals(mapOf(Quality.FINE to 100), tally(4, 0))
        assertTrue(tally(1, 3).getValue(Quality.POOR) > 12)
        assertTrue(tally(7, 3).getValue(Quality.MASTER) > 80)
        assertEquals("the material sets the limit", Quality.NORMAL, Bench.quality(8, Quality.NORMAL))
    }
}
