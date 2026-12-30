package io.github.abecedapo.tabiji.world

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolingTest {
    private val content = Content.load()
    private val world = World(content)
    private fun hero(level: Int = 1) = world.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero.let { it.copy(xp = Levels.start(level)) }

    @Test
    fun `practice raises an attribute, and only as far as the level allows`() {
        var h = hero(10)
        val before = world.attribute(h, Attribute.DEFENSE)
        val news = mutableListOf<News>()
        repeat(200) { day -> world.practised(h, Attribute.DEFENSE, 30, 1000L + day).let { h = it.hero; news += it.news } }
        assertEquals("nine levels let six points through", 6, h.schooled[Attribute.DEFENSE])
        assertEquals(before + 6, world.attribute(h, Attribute.DEFENSE))
        assertEquals(6, news.filterIsInstance<News.Schooled>().size)
        assertEquals(before + 6, (news.last() as News.Schooled).value)
        assertTrue(world.waiting(h))
        // The next levels bring what was earned already.
        val grown = world.studied(h.copy(xp = Levels.start(13) - 1), listOf("lesson.x"), fresh = true)
        assertEquals(8, grown.hero.schooled.values.sum())
        assertTrue(grown.news.any { it is News.Schooled })
    }

    @Test
    fun `learning is at most two of five parts of all growth`() {
        for (level in 1..Levels.MAX) {
            var h = hero(level)
            repeat(400) { d -> for (a in listOf(Attribute.AGILITY, Attribute.DEFENSE, Attribute.INTELLIGENCE, Attribute.WISDOM, Attribute.PERCEPTION)) h = world.practised(h, a, 30, d.toLong()).hero }
            val school = h.schooled.values.sum()
            assertTrue("level $level: $school", school * 100 <= 40 * (school + level - 1))
            if (level > 12) assertTrue(school * 100 >= 36 * (school + level - 1))
            assertTrue("spread over all of them", level < 20 || h.schooled.values.all { it > 0 } && h.schooled.size == 5)
        }
    }

    @Test
    fun `a day has an end`() {
        var h = hero(20)
        repeat(50) { h = world.practised(h, Attribute.WISDOM, 1, 7).hero }
        assertEquals(Schooling.A_DAY, h.practice[Attribute.WISDOM])
        assertEquals(0, world.practiceLeft(h, Attribute.WISDOM, 7))
        assertEquals(Schooling.A_DAY, world.practiceLeft(h, Attribute.WISDOM, 8))
        assertEquals(Schooling.A_DAY + 1, world.practised(h, Attribute.WISDOM, 1, 8).hero.practice[Attribute.WISDOM])
    }

    @Test
    fun `everything around learning is paid once`() {
        var h = hero(3)
        fun gained(r: Result): Int = (r.hero.xp - h.xp).also { h = r.hero }
        assertEquals(TRAINING_XP, gained(world.trained(h, 5, 1)))
        assertEquals(0, gained(world.trained(h, 5, 1)))
        assertEquals("two at once", 2 * TRAINING_XP, gained(world.trained(h, 5, 3)))
        assertEquals(0, gained(world.trained(h, 5, 3)) + gained(world.trained(h, 5, 4)))
        assertEquals(TRAINING_XP, gained(world.trained(h, 6, 1)))
        assertEquals(WEEK_XP, gained(world.week(h, 4)))
        assertEquals(0, gained(world.week(h, 4)))
        assertEquals(WEEK_XP, gained(world.week(h, 11)))
        assertEquals("only the newest week is kept", 1, h.claimed.count { it.startsWith("week.") })
        assertEquals(ERRAND_XP, gained(world.errand(h, "shiro", 5, true)))
        assertEquals(0, gained(world.errand(h, "shiro", 5, true)))
        assertEquals(ERRAND_XP, gained(world.errand(h, "mina", 5, false)))
        assertEquals(0, gained(world.carded(h, 5, 9)))
        assertEquals(CARDS_XP, gained(world.carded(h, 5, 12)))
        assertEquals(0, gained(world.carded(h, 5, 12)))
        assertEquals(5 * CARDS_XP, gained(world.carded(h, 5, 900)))
        assertEquals(0, gained(world.carded(h, 5, 2000)))
        assertEquals(CARDS_XP, gained(world.carded(h, 6, 10)))
    }

    @Test
    fun `whoever learned the first kanji meets signs in fights`() {
        assertTrue(!world.loadout(hero()).signs)
        assertTrue(world.loadout(world.studied(hero(), listOf("lesson.g6"), true).hero).signs)
    }
}
