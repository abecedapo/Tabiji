package io.github.abecedapo.tabiji.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The parts that look at the learner: what sits, what is mixed up, what comes next. */
class TutorTest {
    private val lessons = Lessons.load()
    private val teacher = Teacher(lessons)
    private val tutor = Tutor(teacher)
    private val today = 20_816L

    private fun Quiz.asked(): Question? = (page as? Page.Asked)?.question?.takeIf { verdict == null }

    private fun play(start: Study, day: Long, random: Random = Random(1), knows: (Question) -> Boolean = { true }): Pair<Study, Ended> {
        var s = start
        repeat(900) {
            teacher.finish(s, day)?.let { return it }
            val q = s.running!!.asked()
            if (q == null) s = teacher.turn(s, random)
            else {
                s = teacher.answer(s, if (knows(q)) (if (q.ask == Ask.TYPE) Kana.romaji(q.kana) else q.right) else (q.options - q.right).let { o -> o.firstOrNull { it == "は" || it == "が" } ?: o.first() }, 4, day, random)
                if (s.running?.verdict != null) s = teacher.turn(s, random)
            }
        }
        error("a run never ends")
    }

    private fun knows(vararg chapters: String) = chapters.fold(Study()) { s, c -> play(teacher.startExam(s, c, Random(3)), today).first }
    private val scholar by lazy { knows(*lessons.chapters.map { it.id }.toTypedArray()) }

    // ---- The book

    @Test
    fun `every page can be read by whoever finished its chapter`() {
        assertEquals(12, lessons.stories.size)
        assertEquals(lessons.stories.size, lessons.stories.map { it.id }.distinct().size)
        val order = lessons.chapters.map { it.id }
        assertEquals("pages follow the chapters", lessons.stories.map { order.indexOf(it.after) }.sorted(), lessons.stories.map { order.indexOf(it.after) })
        for (s in lessons.stories) {
            assertTrue(s.id, s.lines.size in 6..11 && s.asks.size == 3 && s.title.length <= 34)
            for (l in s.lines) assertTrue("${s.id}: ${l.jp}", Kana.spells(l.kana) && l.jp.endsWith('。') && l.jp.length in 4..40 && l.en.length in 6..80 && l.jp.count { it == ' ' } == l.kana.count { it == ' ' })
            for (a in s.asks) assertTrue("${s.id}: ${a.ask}", a.wrong.size == 3 && (a.wrong + a.right).distinct().size == 4 && a.ask.endsWith('?'))
        }
        assertTrue(teacher.readable(Study()).isEmpty())
        assertEquals(listOf("r1"), teacher.readable(knows("being", "particles", "adjectives", "verbs", "places")).map { it.id })
        assertEquals(12, teacher.readable(scholar).size)
    }

    @Test
    fun `a page is read, asked about and remembered`() {
        var n = 0
        val (one, out) = play(teacher.startStory(scholar, "r1", Random(2)), today) { n++ > 0 }
        assertEquals(QuizKind.STORY, out.kind)
        assertEquals(listOf("story.r1"), out.reached)
        assertEquals(66, one.pages.getValue("r1").best)
        assertEquals(Stage.KNOWN, one.pages.getValue("r1").stage)
        val (two, again) = play(teacher.startStory(one, "r1", Random(2)), today + 1)
        assertTrue("only the first time is new", again.reached.isEmpty())
        assertEquals(Reading(100, 2, today + 1), two.pages["r1"])
        assertEquals(Stage.MASTERED, play(teacher.startStory(two, "r1", Random(2)), today + 2).first.pages.getValue("r1").stage)
        assertTrue("story.r1" in teacher.reached(two))
        assertTrue("the schedule of signs and topics stays as it was", two.cards == scholar.cards)
    }

    // ---- Listening

    @Test
    fun `listening asks for what is known by eye, and keeps its own schedule`() {
        assertNull(teacher.startListening(Study(), today, Random(1)))
        var s = knows("being", "particles", "adjectives")
        val seen = mutableSetOf<String>()
        repeat(12) { n ->
            s = teacher.startListening(s, today + n, Random(n))!!
            val questions = s.running!!.pages.filterIsInstance<Page.Asked>().map { it.question }
            assertEquals(Teacher.HEARD, questions.size)
            questions.forEach { q ->
                assertTrue("${q.prompt} ${q.options}", q.ask == Ask.HEAR && Kana.spells(q.kana) && q.right in q.options && q.options.size in 3..4 && q.options.none { Kana.spells(it) })
                assertTrue(q.card in s.cards)
            }
            seen += questions.map { it.card }
            s = play(s, today + n, Random(n)) { it.again || it.card != questions.first().card }.first
            assertTrue(s.ears.getValue(questions.first().card).shaky)
        }
        assertTrue("${seen.size}", seen.size > 40)
        assertEquals("what the eyes know is not touched", s.cards, knows("being", "particles", "adjectives").cards)
        assertEquals(seen.size, teacher.overview(s, today + 12).first { it.branch == Branch.LISTENING }.met)
    }

    // ---- What is mixed up

    @Test
    fun `little words that are mixed up are noticed, and trained against each other`() {
        var s = knows("being", "particles", "adjectives", "verbs", "places")
        assertNull(teacher.mixed(s))
        assertTrue(tutor.errands(s, today).isEmpty())
        // Somebody who always takes が where は belongs.
        var day = today + 1
        while (teacher.mixed(s) == null) {
            s = play(teacher.startLesson(s, lessons.lessonOf("g:はが").id, true, Random(day)), day, Random(day)) { q -> q.again || q.ask != Ask.GAP || "は" !in q.options || q.right !in listOf("は", "が") }.first
            assertTrue(++day < today + 60)
        }
        val pair = teacher.mixed(s)!!
        assertEquals(setOf("g:は", "g:が"), setOf(pair.a, pair.b))
        assertEquals(TaskKind.PAIR, tutor.plan(s, day, false).tasks[1].kind)
        val errands = tutor.errands(s, day)
        assertEquals(2, errands.size)
        assertEquals("shiro", errands[0].person)
        assertTrue(errands.all { "は and が" in it.text && it.cards == listOf(pair.a, pair.b) })
        assertEquals("the second one moves", 3, (0..5).map { tutor.errands(s, day + it)[1].person }.distinct().size)
        s = teacher.startDrill(s, errands[0].cards, Random(4), "errand.shiro", errands[0].title)
        val asked = s.running!!.pages.filterIsInstance<Page.Asked>().map { it.question }
        assertTrue("${asked.size}", asked.size in 6..10 && asked.all { it.ask == Ask.GAP && it.right in listOf("は", "が") && "は" in it.options && "が" in it.options })
        assertTrue(asked.map { it.right }.distinct().size == 2)
        s = play(s, day).first
        assertNull("six right answers in a row settle it", teacher.mixed(s))
    }

    // ---- The day

    @Test
    fun `three tasks a day fit the learner, and stay the same until midnight`() {
        val first = tutor.plan(Study(), today, true)
        assertEquals(listOf(Task(TaskKind.LESSON, id = "h1")), first.tasks)
        var s = Study(plan = first)
        s = play(teacher.startLesson(s, "h1", true, Random(1)), today).let { (after, out) -> tutor.did(after, out.kind, out.id, today) }
        assertEquals(setOf(0), s.plan!!.done)
        val more = tutor.plan(s, today, true)
        assertEquals("what was done stays in its place", first.tasks[0], more.tasks[0])
        assertTrue(more.tasks.size == 2 && more.tasks[1].kind == TaskKind.STRENGTHEN)

        for (day in today + 3..today + 60) {
            val voice = day % 2 == 0L
            val plan = tutor.plan(scholar, day, voice)
            assertEquals("$plan", 3, plan.tasks.map { it.kind }.distinct().size)
            assertTrue(voice || plan.tasks.none { it.kind == TaskKind.LISTEN })
            assertEquals(plan, tutor.plan(scholar.copy(plan = plan), day, voice))
        }
        val heard = scholar.copy(plan = Plan(today, listOf(Task(TaskKind.REVIEW), Task(TaskKind.STORY, id = "r1"), Task(TaskKind.LISTEN)), setOf(0)))
        val silent = tutor.plan(heard, today, false)
        assertTrue("a device without a voice offers something else", silent.tasks.none { it.kind == TaskKind.LISTEN } && silent.tasks.size == 3 && silent.done == setOf(0) && silent.tasks.distinct().size == 3)
    }

    @Test
    fun `whoever does their tasks gets around to everything`() {
        var s = scholar
        val kinds = mutableMapOf<TaskKind, Int>()
        for (day in today + 1..today + 42) {
            s = s.copy(plan = tutor.plan(s, day, true))
            s.plan!!.tasks.forEachIndexed { i, t ->
                val r = Random(day * 10 + i)
                kinds.merge(t.kind, 1, Int::plus)
                val begun = when (t.kind) {
                    TaskKind.REVIEW -> teacher.startReview(s, day, r)
                    TaskKind.LESSON -> teacher.startLesson(s, t.id, false, r)
                    TaskKind.STORY -> teacher.startStory(s, t.id, r)
                    TaskKind.LISTEN -> teacher.startListening(s, day, r)!!
                    else -> teacher.startDrill(s, t.cards, r, tutor.run(i))
                }
                assertNotNull("$t begins", begun.running)
                val (after, out) = play(begun, day, r) { q -> r.nextInt(9) > 0 }
                s = tutor.did(after, out.kind, out.id, day)
                assertTrue("$t counts", i in s.plan!!.done)
            }
            assertEquals(3, s.trained[day])
        }
        println("tasks in six weeks: $kinds")
        assertEquals("every page was read", 12, s.pages.size)
        assertTrue(kinds.getValue(TaskKind.LISTEN) >= 5 && (kinds[TaskKind.KANJI] ?: 0) + (kinds[TaskKind.WORDS] ?: 0) >= 3)
        assertEquals("a week has seven days", 21, tutor.week(s, teacher.monday(today + 35)))
        assertTrue("old days are forgotten", s.trained.size <= 15)
    }

    // ---- Mastery

    @Test
    fun `a finished lesson is not mastery`() {
        val views = teacher.overview(scholar, today).associateBy { it.branch }
        assertEquals(148, views.getValue(Branch.KANJI).all)
        assertEquals(148, views.getValue(Branch.KANJI).met)
        assertTrue(views.values.all { (it.stages[Stage.MASTERED] ?: 0) == 0 })
        assertTrue(views.getValue(Branch.GRAMMAR).let { it.met == it.all && it.all > 130 })
        var m = Fsrs.review(null, Grade.GOOD, today)
        val stages = mutableListOf(m.stage)
        repeat(12) { m = Fsrs.review(m, Grade.GOOD, m.due); stages += m.stage }
        assertEquals("one after the other", Stage.entries, stages.distinct())
        assertTrue("${m.last - today} days", stages.indexOf(Stage.MASTERED) >= 5)
        assertEquals("a mistake takes it back", Stage.LEARNING, Fsrs.review(m, Grade.AGAIN, m.due).stage)
        assertEquals(6, teacher.priority(scholar, Branch.KANJI, today + 30).size)
        assertTrue(teacher.priority(scholar, Branch.VOCABULARY, today + 30).all { it.sound.isNotBlank() && it.face.isNotBlank() })
    }

    @Test
    fun `each topic makes the hero stronger once a day`() {
        fun q(card: String, ask: Ask, prompt: String = "?") = Question(card, ask, prompt, "あ", "a")
        var s = Study()
        fun counts(q: Question, day: Long): Branch? = teacher.counts(s, q, day).also { s = it.first }.second
        assertEquals(Branch.READING, counts(q("あ", Ask.SOUND), today))
        assertNull(counts(q("あ", Ask.SIGN), today))
        assertEquals(Branch.KANJI, counts(q("山", Ask.SOUND), today))
        assertEquals(Branch.GRAMMAR, counts(q("g:は", Ask.GAP), today))
        assertEquals(Branch.LISTENING, counts(q("g:は", Ask.HEAR), today))
        assertEquals(Branch.VOCABULARY, counts(q("w:ねこ", Ask.WORD), today))
        assertEquals(Branch.READING, counts(q("s:r1", Ask.TOLD, "Who?"), today))
        assertEquals(Branch.READING, counts(q("s:r1", Ask.TOLD, "What?"), today))
        assertNull(counts(q("s:r1", Ask.TOLD, "What?"), today))
        assertEquals("a new day", Branch.READING, counts(q("あ", Ask.SOUND), today + 1))
        assertEquals(1, s.counted.done.size)
    }

    @Test
    fun `two devices join the new parts as well`() {
        val base = scholar.copy(plan = tutor.plan(scholar, today, true))
        val phone = base.copy(plan = base.plan!!.copy(done = setOf(0)), trained = mapOf(today to 1), carded = Tally(today, setOf("a:1", "a:2")), pages = mapOf("r1" to Reading(66, 1, today)))
        val computer = base.copy(plan = base.plan!!.copy(done = setOf(2)), trained = mapOf(today to 1, today - 1 to 3), carded = Tally(today, setOf("a:2", "a:3")), pages = mapOf("r1" to Reading(100, 2, today - 1)), decks = Decks(listOf(DeckChoice(4, "Core", Branch.VOCABULARY)), 5, at = 9))
        val joined = Study.merge(phone, computer)
        assertEquals(joined, Study.merge(computer, phone))
        assertEquals(joined, Study.merge(joined, computer))
        assertEquals(setOf(0, 2), joined.plan!!.done)
        assertEquals(setOf("a:1", "a:2", "a:3"), joined.carded.done)
        assertEquals(Reading(100, 2, today), joined.pages["r1"])
        assertEquals(5, joined.decks.fresh)
        assertEquals(mapOf(today to 1, today - 1 to 3), joined.trained)
        assertEquals(joined, Study.read(Study.write(joined)))
        assertEquals("yesterday's list is gone", setOf("b"), (Tally(today, setOf("a")) + Tally(today + 1, setOf("b"))).done)
        assertFalse(Tally(today, setOf("a")).with(today + 1, listOf("c")).done.contains("a"))
    }
}
