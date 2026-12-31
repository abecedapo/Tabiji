package io.github.abecedapo.tabiji.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BattleTest {
    private val lessons = Lessons.load()
    private val teacher = Teacher(lessons)
    private val battle = Battle(teacher)
    private val today = 20_800L
    private fun knows(count: Int) = teacher.place(Study(), count, today - 20)

    @Test
    fun `fights teach the whole curriculum in order`() {
        var study = Study()
        val random = Random(1)
        val reached = mutableListOf<String>()
        var shown = 0
        var day = today
        while (battle.chapter(study) != null) {
            val next = battle.next(study, random)
            if (next == null) {
                // Everything was shown, so the final exam is waiting and nothing new comes before it.
                val chapter = battle.ready(study)!!
                val (after, names) = teacher.sat(study, chapter.id, true, listOf("a" to true), day)
                study = after
                reached += names
                continue
            }
            val teach = next.teach!!
            shown++
            assertTrue("${teach.card} is new", teach.card !in study.cards && teach.face.isNotBlank() && !teach.text.isNullOrBlank())
            assertEquals("it asks for what it has shown", teach.card, next.question.card)
            assertTrue("${next.question}", next.question.options.isEmpty() || next.question.right in next.question.options || next.question.ask == Ask.BUILD)
            study = battle.learned(study, teach, shown % 7 != 0, day)
            battle.finished(study, day).let { study = it.first; reached += it.second }
            if (shown % 12 == 0) day++
        }
        assertEquals("every sign, rule and kanji once", lessons.lessons.sumOf { it.cards.size }, shown)
        assertEquals("every lesson and every chapter", lessons.lessons.map { "lesson.${it.id}" }.toSet() + lessons.chapters.map { "chapter.${it.id}" }, reached.toSet())
        assertEquals("and each of them once", reached.size, reached.toSet().size)
    }

    @Test
    fun `there is always something to ask, and it can be answered`() {
        for (count in 0..lessons.chapters.size) {
            var study = knows(count)
            val random = Random(count)
            if (count == 0) assertNull("nothing is known yet", battle.strike(study, today, random, 50))
            repeat(150) {
                battle.strike(study, today, random, 50)?.let { c ->
                    assertTrue("${c.question}", c.question.accepts(c.question.right) && c.seconds == null && c.question.options.size != 1)
                    assertTrue(c.question.ask != Ask.BUILD || c.tiles > 0)
                }
                val w = battle.ward(study, today, random, written = it % 3 == 0)
                assertTrue("$w", w.question.accepts(w.question.right) && (w.teach != null || w.seconds!! in 5..40))
                if (w.question.ask == Ask.TYPE && count > 0) assertTrue("${w.question.kana} can be read", teacher.canRead(study, w.question.kana))
            }
            battle.word(study, today, random)?.let { w ->
                study = battle.learned(study, w.teach!!, true, today)
                assertTrue(w.teach!!.card in study.cards && w.teach!!.meaning!!.isNotEmpty())
            }
        }
    }

    @Test
    fun `what is due comes first in a fight`() {
        val study = knows(2).let { s -> s.copy(cards = s.cards.mapValues { (id, m) -> if (id == "ね") m.copy(due = today - 3) else m.copy(due = today + 30) }) }
        val asked = (1..40).map { battle.strike(study, today, Random(it), 0)!!.question.card }
        assertTrue("$asked", asked.count { it == "ね" } > 5)
    }

    @Test
    fun `only a few new words join in one day`() {
        var study = knows(1)
        val random = Random(3)
        var words = 0
        while (true) { val w = battle.word(study, today, random) ?: break; study = battle.learned(study, w.teach!!, true, today); words++ }
        assertEquals(Battle.A_DAY, words)
        assertNotNull(battle.word(study, today + 1, random))
    }

    @Test
    fun `a final exam covers its chapter, and is harder than a lesson`() {
        for (c in lessons.chapters) repeat(5) { n ->
            val asked = battle.exam(c, Random(n))
            val first = asked.take(25)
            assertTrue("there is a clock on everything", asked.all { it.seconds != null && it.teach == null })
            assertTrue("${c.id}: ${first.map { it.question.card }}", first.map { lessons.lessonOf(it.question.card).id }.toSet().size >= minOf(c.lessons.size, 8) - 1)
            assertTrue(asked.all { q -> lessons.chapterOf(lessons.lessonOf(q.question.card).id) == c && q.question.accepts(q.question.right) })
            val own = first.count { it.question.ask != Ask.MEANING && it.question.ask != Ask.SOUND }
            assertTrue("${c.id}: $own of 25 ask for Japanese or for typing", own >= 13)
            assertTrue("not the same thing again and again", first.map { it.question.prompt }.toSet().size >= 18)
        }
    }

    @Test
    fun `the check finds the place where somebody stops knowing`() {
        for (known in 0..lessons.chapters.size) {
            var low = 0; var high = lessons.chapters.size; var asked = 0
            while (low < high) {
                val at = if (low < 2) low else (low + high) / 2
                val probe = teacher.probe(lessons.chapters[at], Random(known * 31 + at))
                assertEquals(Teacher.PROBE, probe.size)
                assertTrue(probe.all { q -> q.right in q.options && lessons.chapterOf(lessons.lessonOf(q.card).id).id == lessons.chapters[at].id })
                asked += probe.size
                if (at < known) low = at + 1 else high = at
            }
            assertEquals(known, low)
            assertTrue("$asked questions", asked <= 35)
            val study = teacher.place(Study(), low, today)
            assertEquals(lessons.chapters.take(known).map { it.id }, lessons.chapters.filter { teacher.passed(study, it.id) }.map { it.id })
            assertEquals(lessons.chapters.getOrNull(known)?.id, battle.chapter(study)?.id)
            assertTrue("not everything is due on one day", (1..70).all { d -> study.cards.values.count { it.due == today + d } <= 25 })
        }
    }

    @Test
    fun `five daily quests for everybody`() {
        val dares = Dares(teacher)
        assertEquals(DareKind.entries.toSet(), dares.of(today).toSet())
        assertEquals(dares.of(today), dares.of(today))
        assertTrue((1L..9L).map { dares.of(it) }.toSet().size > 4)
        assertTrue(!dares.open(Study()))
        // Six signs are enough for all of them.
        var few = Study()
        repeat(6) { few = battle.learned(few, battle.next(few, Random(it))!!.teach!!, true, today) }
        for (study in listOf(few, knows(1), knows(4), knows(lessons.chapters.size))) {
            assertTrue(dares.open(study))
            for (kind in DareKind.entries) for (level in DareLevel.entries) repeat(8) { n ->
                val all = dares.questions(study, kind, level, today, Random(n))
                assertEquals("$kind $level", level.questions, all.size)
                for (c in all) {
                    val q = c.question
                    assertTrue("$kind $q", q.accepts(q.right))
                    if (q.ask == Ask.BUILD && q.tell == null) assertEquals("$kind ${q.right}", q.right.toList().sorted(), q.options.joinToString("").toList().sorted())
                    if (kind == DareKind.TYPING) assertTrue(q.ask == Ask.TYPE && c.seconds!! >= 3)
                    if (kind == DareKind.MEMORY) assertTrue(c.tiles in 3..6 && q.prompt == q.right)
                }
            }
        }
    }
}
