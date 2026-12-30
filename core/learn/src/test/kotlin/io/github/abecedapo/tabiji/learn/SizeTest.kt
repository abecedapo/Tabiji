package io.github.abecedapo.tabiji.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The server refuses what is too large, so even somebody who knows everything has to fit. */
class SizeTest {
    private val lessons = Lessons.load()

    @Test
    fun `everything that can be learned fits into a save`() {
        val m = Memory(1234.567890123456, 5.123456789012345, 20_900, 22_345, 123, 45, true)
        val words = lessons.words.keys + List(300) { "ことば$it" }
        val all = Study(
            cards = (lessons.cards.keys + words.map { Teacher.WORD + it }).associateWith { m }, ears = (lessons.cards.keys + words.map { Teacher.WORD + it }).associateWith { m },
            lessons = lessons.lessons.map { it.id }.toSet(), exams = lessons.chapters.associate { it.id to ExamRecord(Standing.MASTERED, 100, emptySet(), 9) },
            days = (20_000L..21_500L).associateWith { 120 }, trials = List(Teacher.TRIALS) { Trial("g:なければならない", "g:なければならない") },
            notes = lessons.cards.keys.take(120).associateWith { Note("x".repeat(Teacher.NOTE), "Marcel", 1_800_000_000_000) }, words = words.associateWith { 20_900L },
            pages = lessons.stories.associate { it.id to Reading(100, 12, 20_900) }, carded = Tally(20_900, List(500) { "17000000${100000 + it}" }.toSet()), counted = Tally(20_900, lessons.cards.keys),
            decks = Decks(List(20) { DeckChoice(1_700_000_000_000L + it, "A rather long name of a deck::With a part $it", Branch.VOCABULARY) }),
        )
        val size = Study.write(all).length
        println("the largest study has $size letters")
        assertTrue("$size", size < 300_000)
        assertEquals(all, Study.read(Study.write(all)))
        assertTrue("a question to a friend names its card", lessons.cards.keys.all { it.length <= 12 })
    }

    @Test
    fun `a study from before still opens`() {
        val old = """{"version":1,"cards":{"あ":{"stability":2.3065,"difficulty":2.118103970459016,"last":20816,"due":20818,"right":1},"い":{"stability":0.5,"difficulty":6.4,"last":20816,"due":20817,"right":1,"wrong":2,"shaky":true}},"lessons":["h1"],"days":{"20816":12},"typing":true}"""
        val study = Study.read(old)!!
        assertEquals(Memory(2.3065, 2.118103970459016, 20816, 20818, 1), study.cards["あ"])
        assertEquals(Memory(0.5, 6.4, 20816, 20817, 1, 2, true), study.cards["い"])
        assertTrue(study.typing && study.lessons == setOf("h1") && study.ears.isEmpty() && study.plan == null)
        assertEquals(study, Study.read(Study.write(study)))
    }
}
