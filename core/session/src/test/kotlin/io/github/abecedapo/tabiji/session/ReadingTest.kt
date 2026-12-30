package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.learn.Fsrs
import io.github.abecedapo.tabiji.learn.Grade
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Trial
import io.github.abecedapo.tabiji.learn.Tutor
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.rules.Delve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The world and the lessons are written apart from each other. Here they have to agree. */
class ReadingTest {
    private val lessons = Lessons.load()
    private val content = Content.load()

    @Test
    fun `the world asks only for what the lessons teach`() {
        val milestones = Teacher(lessons).reached(Study(lessons = lessons.lessons.map { it.id }.toSet())) + lessons.chapters.map { "chapter.${it.id}" } + lessons.stories.map { "story.${it.id}" }
        val asked = content.steps.values.mapNotNull { it.second.learned } + content.beings.values.flatMap { b -> b.talks.flatMap { it.need.learned } } + content.unlocks.flatMap { it.need.learned } + content.places.values.flatMap { p -> p.paths.flatMap { it.need.learned } }
        asked.forEach { assertTrue(it, it in milestones) }
        lessons.stories.forEach { assertTrue("${it.id} is about ${it.place}", it.place in content.places) }
        Tutor(Teacher(lessons)).let { t -> (0L..5L).flatMap { d -> t.errands(Study(cards = mapOf("g:に" to Fsrs.review(null, Grade.GOOD, 1)), trials = List(4) { Trial("g:に", "g:で") }), d) } }
            .forEach { e -> assertTrue("${e.person} at ${e.place}", content.beings.getValue(e.person).let { it.person && it.place == e.place }) }
        content.puzzles.values.forEach { (_, p) -> assertTrue(p.id, lessons.chapters.any { it.id == p.script }) }
        assertTrue("a puzzle and a fight need different names", (content.puzzles.keys.toList() + content.foes.keys + content.masters.keys + content.caves.flatMap { d -> listOf(d.short) + (0..Delve.DEEPEST).map { Delve.id(d.long, it) } }).let { it.size == it.toSet().size })
    }

    @Test
    fun `every word of the world can be read after the lessons, with the same spelling`() {
        val teacher = Teacher(lessons)
        val all = Study(lessons = lessons.lessons.map { it.id }.toSet())
        val wrong = content.words.values.filter { w ->
            assertTrue(w.kana, teacher.canRead(all, w.kana))
            // The little word は is said wa, and を is said o: at the end of two greetings, behind every topic, and inside a few calls.
            val topic = w.id in listOf("konnichiwa", "konbanwa", "onihasoto", "fukuhauchi") || w.id.endsWith(".wa")
            !topic && Kana.romaji(w.kana.replace('を', 'お')) != w.romaji.replace(" ", "")
        }
        assertEquals(emptyList<String>(), wrong.map { "${it.id} ${it.kana} ${it.romaji}" })
    }
}
