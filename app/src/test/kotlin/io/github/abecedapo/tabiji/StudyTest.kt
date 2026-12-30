package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiGrade
import io.github.abecedapo.tabiji.anki.FakeAnki
import io.github.abecedapo.tabiji.anki.FakeAnki.Companion.card
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.VoiceState
import io.github.abecedapo.tabiji.game.helps
import io.github.abecedapo.tabiji.game.reviewedCards
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Branch
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.QuizKind
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.TaskKind
import io.github.abecedapo.tabiji.learn.Trial
import io.github.abecedapo.tabiji.learn.Tutor
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.world.Attribute
import io.github.abecedapo.tabiji.world.CARDS_A_DAY
import io.github.abecedapo.tabiji.world.CARDS_XP
import io.github.abecedapo.tabiji.world.Done
import io.github.abecedapo.tabiji.world.ERRAND_XP
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Schooling
import io.github.abecedapo.tabiji.world.TRAINING_XP
import io.github.abecedapo.tabiji.world.World
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Training, the book, listening, jobs for what is hard, and cards from another app. */
@OptIn(ExperimentalCoroutinesApi::class)
class StudyTest : Players() {

    private fun TestScope.alone(): Controller = phone(FakeMemory("Ana"), null).also { it.begin("Ana") }

    /** Goes through whatever is running. [knows] says whether the player is right. */
    private fun Controller.run(knows: (Int) -> Boolean = { true }) {
        var n = 0
        repeat(400) {
            if (now.screen != Screen.LESSON) return
            val quiz = now.study.running ?: return
            val q = (quiz.page as? Page.Asked)?.question
            if (q == null || quiz.verdict != null) desk.next()
            else desk.answer(if (q.options.isEmpty() || knows(n++)) q.right else q.options.first { it != q.right })
        }
        error("a run never ends")
    }

    private fun Controller.passes(vararg chapters: String) = chapters.forEach { desk.startExam(it); run() }

    @Test
    fun `three tasks a day are paid once, and a week of them as well`() = runTest {
        val a = alone()
        assertNull("nobody plans on the first screen", a.now.study.plan)
        a.open(Screen.LEARN)
        assertEquals(listOf(TaskKind.LESSON), a.now.study.plan!!.tasks.map { it.kind })
        a.desk.startTask(0); a.run()
        assertEquals(Screen.RESULT, a.now.screen)
        assertEquals(setOf(0), a.now.study.plan!!.done)
        val first = a.now.earned.filterIsInstance<News.Experience>().single().amount
        assertEquals("a lesson and a task, in one sum", World.LESSON_XP + TRAINING_XP, first)
        val xp = a.hero.xp
        a.desk.startLesson("h1"); a.run()
        assertEquals("the same once more brings nothing", xp, a.hero.xp)
        // More room appears once there is something to train.
        assertTrue(a.now.study.plan!!.tasks.size >= 2)

        a.passes("hiragana", "katakana", "being")
        var weeks = 0
        repeat(7) {
            wait(24 * 3_600_000L)
            a.open(Screen.LEARN)
            val plan = a.now.study.plan!!
            assertEquals("$plan", 3, plan.tasks.size)
            plan.tasks.indices.forEach { i -> a.desk.startTask(i); a.run(); if (a.now.earned.filterIsInstance<News.Coins>().any { it.amount >= 60 }) weeks++ }
            assertEquals(setOf(0, 1, 2), a.now.study.plan!!.done)
        }
        assertTrue("seven days touch two weeks at most", weeks in 1..2)
        assertTrue(a.hero.claimed.any { it.startsWith("week.") })
    }

    @Test
    fun `right answers make the hero stronger, each topic once a day`() = runTest {
        val a = alone()
        a.desk.startLesson("h1"); a.run()
        val signs = a.hero.practice.getValue(Attribute.WISDOM)
        assertTrue("$signs", signs in 5..10)
        a.desk.train(listOf("あ", "い", "う")); a.run()
        assertEquals("again on the same day teaches, but does not count", signs, a.hero.practice[Attribute.WISDOM])
        wait(24 * 3_600_000L)
        a.desk.train(listOf("あ", "い", "う")); a.run { it > 2 }
        assertTrue(a.hero.practice.getValue(Attribute.WISDOM) in signs..signs + 3)
        assertEquals(Attribute.DEFENSE, Branch.KANJI.helps)
        assertEquals("five branches, five attributes", 5, Branch.entries.map { it.helps }.distinct().size)
        assertEquals("nothing is lost when the game is closed", a.hero.practice, phone(memories.getValue(a), null).hero.practice)
    }

    @Test
    fun `a page of the book is read, asked about and part of a quest`() = runTest {
        val a = alone()
        a.passes("hiragana", "katakana", "being", "particles", "adjectives", "verbs", "places")
        a.desk.startStory("r1")
        assertTrue(a.now.study.running!!.page is Page.Read)
        val wisdom = a.hero.practice[Attribute.WISDOM] ?: 0
        a.run()
        assertEquals(QuizKind.STORY, a.now.ended!!.kind)
        assertTrue("story.r1" in a.hero.learned)
        assertTrue(a.now.earned.filterIsInstance<News.Experience>().single().amount >= World.STORY_XP)
        assertEquals("three questions about it", minOf(wisdom + 3, Schooling.A_DAY), a.hero.practice[Attribute.WISDOM])
        val xp = a.hero.xp
        a.desk.startStory("r1"); a.run()
        assertEquals(xp, a.hero.xp)
    }

    @Test
    fun `listening needs a voice, and a device without one never asks for it`() = runTest {
        val a = alone()
        a.passes("hiragana", "katakana", "being", "particles")
        a.desk.voice(VoiceState.MISSING)
        repeat(12) { wait(24 * 3_600_000L); a.open(Screen.LEARN); assertTrue(a.now.study.plan!!.tasks.none { it.kind == TaskKind.LISTEN }) }
        a.desk.voice(VoiceState.READY)
        a.desk.startListening()
        assertEquals(QuizKind.LISTENING, a.now.study.running!!.kind)
        assertTrue(a.now.study.running!!.pages.all { (it as Page.Asked).question.ask == Ask.HEAR })
        a.run()
        assertTrue(a.now.study.ears.size >= 6)
        assertTrue(a.hero.practice.getValue(Attribute.PERCEPTION) >= 6)
    }

    @Test
    fun `somebody in the world has a job for what is mixed up`() = runTest {
        val a = alone()
        a.passes("hiragana", "katakana", "being", "particles", "adjectives", "verbs", "places")
        assertTrue(a.desk.errands().isEmpty())
        val now = a.now
        memories.getValue(a).let { m -> m.write(Memory.STUDY, Study.write(now.study.copy(trials = List(4) { Trial("g:に", "g:で") }))); m.write(Memory.HERO, io.github.abecedapo.tabiji.world.Saves.write(a.hero.copy(known = world.content.places.keys))) }
        val b = phone(memories.getValue(a), null)
        val jobs = b.desk.errands()
        assertEquals(2, jobs.size)
        val bond = b.hero.bonds[jobs[1].person] ?: 0
        b.desk.startErrand(jobs[1]); b.run()
        assertTrue(b.now.earned.filterIsInstance<News.Experience>().single().amount >= ERRAND_XP)
        assertEquals(bond + 2, b.hero.bonds[jobs[1].person])
        assertTrue("it was about that, and now it is settled", b.desk.errands().isEmpty() && b.desk.teacher.mixed(b.now.study) == null)
    }

    @Test
    fun `a sign on a blow is read instead of guarding`() = runTest {
        val a = alone()
        a.passes("hiragana", "katakana", "being")
        memories.getValue(a).write(Memory.HERO, io.github.abecedapo.tabiji.world.Saves.write(a.hero.copy(place = "clearing", known = a.hero.known + "clearing", done = listOf(Done("start.boar")) + world.content.quests.getValue("boar").steps.map { Done(it.id) })))
        var seen = 0
        repeat(12) { n ->
            val b = phone(memories.getValue(a), null, seed = 100L + n)
            b.fightAlone()
            repeat(40) {
                val f = b.now.fight ?: return@repeat
                if (f.over) return@repeat
                if (f.intent is Intent.Strike && f.sign(0)) {
                    val hp = f.fighters[0].hp
                    b.choose(Choice.SHIELD)
                    val q = b.now.asking!!.question
                    assertTrue("${q.card} is a kanji", q.card.length == 1 && q.right in q.options)
                    b.answerSkill(q.right)
                    assertTrue(b.now.fight!!.fighters[0].hp < hp)
                    seen++
                } else b.playTurn()
            }
        }
        assertTrue("$seen signs", seen >= 3)
    }

    // ---- Cards from another app

    private fun decks(new: Int = 4) = FakeAnki(
        "Core 2k::Vocabulary" to List(8) { card(100L + it, "word $it", "meaning $it") } + List(new) { card(200L + it, "new $it", "meaning $it", new = true) },
        "Kanji" to List(5) { card(300L + it, "sign $it", "meaning $it") },
        "Biology" to List(5) { card(400L + it, "cell $it", "x") },
    )

    private fun TestScope.turn(a: Controller, seconds: Int = 4, grade: AnkiGrade = AnkiGrade.GOOD) {
        wait(100)
        a.cards.reveal(); wait(seconds * 1000L); a.cards.answer(grade); wait(100)
    }

    @Test
    fun `own cards are reviewed here, and Anki keeps the schedule`() = runTest {
        val a = alone()
        val anki = decks()
        a.open(Screen.CARDS); a.cards.look(anki); wait(100)
        assertEquals(AnkiAccess.READY, a.now.cards.access)
        val (words, signs) = a.now.cards.decks!!
        a.cards.begin(); wait(100)
        assertTrue("without a chosen deck there is nothing to turn over", a.now.cards.finished)
        a.cards.stop(); wait(100)
        a.cards.toggle(words); a.cards.toggle(signs)
        assertEquals(listOf(Branch.VOCABULARY, Branch.KANJI), a.now.study.decks.chosen.map { it.branch })
        a.cards.fresh(2)
        a.cards.begin()
        val order = mutableListOf<Long>()
        repeat(15) { wait(100); order += a.now.cards.card!!.card.note; turn(a) }
        wait(200)
        assertTrue(a.now.cards.finished)
        assertEquals("both decks, and only two of the new cards", (100L..107L) + listOf(200L, 201L) + (300L..304L), order)
        assertEquals(order, anki.answers.map { it.first })
        assertTrue("the time goes along", anki.answers.all { it.third in 4000..4500 })
        assertEquals(15, a.now.study.reviewedCards(a.now.day))
        assertEquals(10, a.hero.practice[Attribute.AGILITY])
        assertEquals(5, a.hero.practice[Attribute.DEFENSE])
        assertEquals(CARDS_XP, a.hero.xp)
        a.back(); wait(100)
        assertEquals("from the table to the decks, and only then away", Screen.CARDS, a.now.screen)
        a.back()
        assertEquals(Screen.LEARN, a.now.screen)
    }

    @Test
    fun `a review is paid once and only once, wherever it was done`() = runTest {
        val a = alone()
        val anki = decks()
        a.cards.look(anki); wait(100)
        a.now.cards.decks!!.take(2).forEach(a.cards::toggle)
        a.cards.begin()
        // Again brings the card back. It counts the first time.
        turn(a, grade = AnkiGrade.AGAIN)
        assertEquals(1, a.hero.practice[Attribute.AGILITY])
        // Clicking through brings nothing, here or later from outside.
        repeat(3) { turn(a, seconds = 0) }
        assertEquals(1, a.hero.practice[Attribute.AGILITY])
        assertEquals(3, a.now.cards.quick)
        assertEquals("Anki got all of them", 4, anki.answers.size)
        a.cards.stop(); wait(100)
        assertEquals("nothing of that comes in through the other door", 0, a.now.cards.outside)
        assertEquals(1, a.now.study.reviewedCards(a.now.day))

        anki.outside("Kanji", 3)
        a.cards.look(anki); wait(100)
        assertEquals(3, a.now.cards.outside)
        assertEquals(3, a.hero.practice[Attribute.DEFENSE])
        repeat(3) { a.cards.look(anki); wait(100) }
        assertEquals(3, a.hero.practice[Attribute.DEFENSE])
        // Another device of the same player, with the study that both share.
        val copy = FakeMemory("Ana").also { m -> m.texts += memories.getValue(a).texts }
        val b = phone(copy, null)
        b.cards.look(anki); wait(100)
        assertEquals(3, b.hero.practice[Attribute.DEFENSE])
        // What was only counted on one of them is known on the other one after both have joined.
        anki.outside("Kanji", 1)
        a.cards.look(anki); wait(100)
        val joined = Study.merge(a.now.study, b.now.study)
        assertEquals(5, joined.reviewedCards(a.now.day))

        a.cards.outside(false)
        anki.outside("Kanji", 1)
        a.cards.look(anki); wait(100)
        assertEquals("only if the player wants that", 4, a.hero.practice[Attribute.DEFENSE])
    }

    @Test
    fun `there is an end to what a day pays`() = runTest {
        val a = alone()
        val anki = FakeAnki("Core" to List(100) { card(1000L + it, "w$it", "m$it") })
        a.cards.look(anki); wait(100)
        a.cards.toggle(a.now.cards.decks!!.single())
        a.cards.begin()
        repeat(100) { turn(a, 2) }
        wait(100)
        assertTrue(a.now.cards.finished)
        assertEquals(100, anki.answers.size)
        assertEquals(CARDS_A_DAY / 10 * CARDS_XP, a.hero.xp)
        assertEquals(Schooling.A_DAY, a.hero.practice[Attribute.AGILITY])
        wait(24 * 3_600_000L)
        assertEquals("a new day", 0, a.now.study.reviewedCards(a.now.day))
    }

    @Test
    fun `without Anki, without permission and with a broken one the game goes on`() = runTest {
        val a = alone()
        val anki = decks()
        anki.state = AnkiAccess.NOT_FOUND
        a.cards.look(anki); wait(100)
        assertEquals(AnkiAccess.NOT_FOUND, a.now.cards.access)
        anki.state = AnkiAccess.NEEDS_PERMISSION
        a.cards.look(anki); wait(100)
        assertEquals(AnkiAccess.NEEDS_PERMISSION, a.now.cards.access)
        anki.state = AnkiAccess.READY
        a.cards.look(anki); wait(100)
        a.cards.toggle(a.now.cards.decks!!.first())
        a.cards.begin(); wait(100)
        a.cards.reveal(); wait(3000)
        anki.broken = true
        a.cards.answer(AnkiGrade.GOOD); wait(100)
        assertTrue(a.now.cards.problem!!.contains("did not answer"))
        assertFalse(a.now.cards.running)
        assertNull("what did not arrive does not count", a.hero.practice[Attribute.AGILITY])
        anki.broken = false
        a.cards.look(anki); wait(100)
        assertNull(a.now.cards.problem)
        a.cards.begin(); wait(100)
        // The card was deleted over there while it was on the table.
        anki.outside("Core 2k::Vocabulary", 1)
        turn(a)
        assertTrue(a.now.cards.problem!!.contains("no longer knows this card"))
        assertNotNull(a.now.cards.card)
    }

    @Test
    fun `training works the same for two who travel together`() = runTest {
        val server = InMemoryServer()
        val (a, b) = pair(server)
        a.open(Screen.LEARN); a.desk.startTask(0); a.run()
        wait(60_000, server)
        assertTrue("lesson.h1" in a.hero.learned && "lesson.h1" !in b.hero.learned)
        assertTrue(b.now.friend.letter!!.friend.week!!.any { it })
        assertEquals("nothing about tasks or cards reaches the friend", 0, b.desk.tutor.week(b.now.study, b.now.day))
        assertTrue(Tutor.WEEK < 21)
    }
}
