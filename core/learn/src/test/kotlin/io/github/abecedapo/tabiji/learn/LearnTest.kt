package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Hue
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Stone
import io.github.abecedapo.tabiji.rules.Verse
import kotlin.random.Random

class LearnTest {
    private val lessons = Lessons.load()
    private val teacher = Teacher(lessons)
    private val today = 20_816L

    // ---- The algorithm

    @Test
    fun `the schedule equals the reference implementation`() {
        val text = javaClass.getResourceAsStream("/fsrs6-reference.json")!!.readBytes().decodeToString()
        var compared = 0
        for (history in Json.parseToJsonElement(text).jsonArray) {
            var day = 0L
            var memory: Memory? = null
            for (row in history.jsonArray.map { it.jsonArray }) {
                memory = Fsrs.review(memory, Grade.entries[row[0].jsonPrimitive.int - 1], day)
                assertEquals(row[1].jsonPrimitive.double, memory.stability, 0.0002 * maxOf(1.0, memory.stability))
                assertEquals(row[2].jsonPrimitive.double, memory.difficulty, 0.0002)
                assertEquals(row[3].jsonPrimitive.int.toLong(), memory.due - day)
                day += row[4].jsonPrimitive.int
                compared++
            }
        }
        assertTrue(compared > 80)
    }

    // ---- Kana

    @Test
    fun `sounds are spelled and typed answers are understood`() {
        mapOf(
            "しゃしん" to "shashin", "きって" to "kitte", "がっこう" to "gakkou", "ケーキ" to "kēki", "コーヒー" to "kōhī", "マッチ" to "matchi",
            "パーティー" to "pātī", "フォーク" to "fōku", "チェス" to "chesu", "ぎゅうにゅう" to "gyuunyuu", "を" to "wo", "ほん" to "hon",
        ).forEach { (kana, sound) -> assertEquals(sound, Kana.romaji(kana)) }
        fun yes(kana: String, vararg typed: String) = typed.forEach { assertTrue("$it for $kana", Kana.accepts(kana, it)) }
        fun no(kana: String, vararg typed: String) = typed.forEach { assertFalse("$it for $kana", Kana.accepts(kana, it)) }
        yes("し", "shi", "si", " Shi "); no("し", "chi", "", "sh")
        yes("つ", "tsu", "tu"); yes("ふね", "fune", "hune"); yes("じしょ", "jisho", "zisyo", "jisyo")
        yes("がっこう", "gakkou", "gakkō", "gakkoo".replace("oo", "ou")); no("がっこう", "gako", "gakou", "gakko")
        yes("ケーキ", "kēki", "keeki", "ke-ki", "keiki"); no("ケーキ", "keki")
        yes("おかあさん", "okaasan", "okāsan"); no("おかあさん", "okasan")
        yes("えんぴつ", "enpitsu", "empitsu", "ennpitsu"); yes("こおり", "koori", "kōri"); yes("せんせい", "sensei", "sensē")
        yes("ざっし", "zasshi", "zassi"); yes("マッチ", "matchi", "macchi"); yes("パーティー", "pātī", "paatii", "pa-ti-")
        lessons.words.values.forEach { assertTrue(it.kana, Kana.accepts(it.kana, it.romaji)) }
    }

    // ---- Content

    @Test
    fun `everything that is asked was taught, in this lesson or before`() {
        val problems = mutableListOf<String>()
        fun check(fine: Boolean, say: () -> String) { if (!fine) problems += say() }
        for (c in lessons.chapters.filter { it.kind == Teaches.SCRIPT }) {
            val taught = mutableSetOf<String>()
            for (l in c.lessons) {
                taught += l.id
                l.words.forEach { w ->
                    check(lessons.words[w] != null) { "$w has no meaning" }
                    check(lessons.needs(w)?.all { it in taught } == true) { "$w in ${l.id} needs ${lessons.needs(w)}" }
                    check(lessons.needs(w)?.contains(l.id) == true || l.id == "h1" || l.id == "k1") { "$w in ${l.id} trains nothing new" }
                }
                check(l.words.map(Kana::romaji).distinct().size == l.words.size) { "${l.id}: two words sound the same" }
                check(l.words.size >= 6) { "${l.id} has too few words" }
                l.cards.forEach { id -> check(lessons.cards[id]?.hint?.isNotBlank() == true) { "$id has no hint" } }
            }
        }
        assertEquals("46 basic signs", 46, lessons.chapter("hiragana").lessons.take(5).flatMap { it.cards }.distinct().size)
        assertEquals(46, lessons.chapter("katakana").lessons.take(5).flatMap { it.cards }.distinct().size)
        check(lessons.cards.keys == lessons.lessons.flatMap { it.cards }.toSet()) { "a card belongs to no lesson" }
        lessons.cards.values.forEach { card ->
            card.samples.forEach { s -> check(s.wrong.none { Kana.accepts(s.kana, it) } && s.wrong.size == 2) { "${s.kana}: a wrong answer is right" } }
        }
        lessons.lessons.flatMap { it.cards }.forEach { a -> lessons.lookAlikes(a).filter { !it.startsWith("g:") }.forEach { b -> check(b in lessons.forms) { "$a is compared with $b, which nobody teaches" } } }
        assertEquals("", problems.joinToString("\n"))
    }

    // ---- Runs

    private fun Quiz.question() = (page as? Page.Asked)?.question

    /** Answers with [knows] and plays the run to its end. */
    private fun play(start: Study, day: Long, random: Random, seconds: Int = 4, knows: (Question) -> Boolean): Pair<Study, Ended> {
        var s = start
        var turns = 0
        while (true) {
            teacher.finish(s, day)?.let { return it }
            assertTrue("a run never ends", ++turns < 900)
            val q = s.running!!.question()
            if (q == null) { s = teacher.turn(s, random); continue }
            examine(q)
            val wrong = q.options.firstOrNull { it != q.right } ?: "x"
            s = teacher.answer(s, if (knows(q)) (if (q.ask == Ask.TYPE) Kana.romaji(q.kana) else q.right) else wrong, seconds, day, random)
            if (s.running?.verdict != null) s = teacher.turn(s, random)
        }
    }

    private fun examine(q: Question) {
        val name = "${q.ask} ${q.prompt} ${q.options}"
        when (q.ask) {
            Ask.TYPE -> assertTrue(name, q.options.isEmpty())
            Ask.BUILD -> if (lessons.card(q.card).written) assertTrue(name, teacher.tiles(q) in 2..4 && q.options.size in 4..7) else { assertTrue(name, teacher.pieces(q.kana).groupBy { it }.all { (p, n) -> q.options.count { it == p } >= n.size }); assertTrue(name, q.options.size >= teacher.pieces(q.kana).size + 2) }
            else -> { assertTrue(name, q.right in q.options); assertEquals(name, q.options.size, q.options.distinct().size); assertTrue(name, q.options.size in 3..4) }
        }
        assertFalse(name, q.ask == Ask.SIGN && Kana.spells(q.right) && q.options.count { Kana.romaji(it) == Kana.romaji(q.right) } != 1)
        assertTrue(name, q.prompt.isNotBlank())
    }

    @Test
    fun `a lesson teaches, asks both ways and enters the schedule`() {
        for (l in lessons.lessons) for (skip in listOf(false, true)) repeat(3) { n ->
            val before = lessons.lessons.takeWhile { it.id != l.id }.map { it.id }.toSet()
            val random = Random(n)
            val start = teacher.startLesson(Study(lessons = before), l.id, skip, random)
            assertEquals(skip, start.running!!.pages.none { it is Page.Show || it is Page.Say })
            start.running!!.pages.filterIsInstance<Page.Asked>().forEach { p ->
                if (lessons.teaches(l.id) == Teaches.SCRIPT && (p.question.ask == Ask.SIGN || p.question.ask == Ask.SOUND)) assertTrue("${l.id} asks something new: ${p.question}", lessons.needs(p.question.kana)!!.all { it in before + l.id })
            }
            val (after, out) = play(start, today, random) { true }
            assertEquals(listOf("lesson.${l.id}"), out.reached)
            assertTrue(l.id in after.lessons && l.cards.all { after.cards.getValue(it).due > today })
            assertNull(after.running)
            assertTrue("no second reward", play(teacher.startLesson(after, l.id, true, random), today, random) { true }.second.reached.isEmpty())
        }
    }

    @Test
    fun `mistakes return until they are right`() {
        val random = Random(1)
        val seen = mutableMapOf<String, Int>()
        val (after, out) = play(teacher.startLesson(Study(), "h1", false, random), today, random) { q -> (seen.merge(q.prompt + q.ask, 1, Int::plus) ?: 1) > 2 || q.card != "あ" }
        assertTrue(out.bad >= 2)
        assertEquals(listOf("あ"), out.missed)
        assertTrue("what was hard returns first", after.cards.getValue("あ").due <= after.cards.getValue("い").due)
    }

    private fun exam(study: Study, chapter: String, right: Int, random: Random = Random(3)): Pair<Study, Ended> {
        var n = 0
        return play(teacher.startExam(study, chapter, random), today, random) { n++ < right }
    }

    @Test
    fun `the exam can be taken at once, and its marks follow the plan`() {
        assertEquals(20, teacher.startExam(Study(), "hiragana", Random(1)).running!!.questions)
        val (mastered, out) = exam(Study(), "hiragana", 20)
        assertEquals(Standing.MASTERED, out.standing)
        assertTrue("chapter.hiragana" in out.reached && "lesson.h8" in out.reached)
        assertEquals(8, mastered.lessons.size)
        val due = mastered.cards.values.map { it.due - today }
        assertTrue("known signs do not come back all at once", due.min() >= 3 && due.groupBy { it }.maxOf { it.value.size } <= 10)
        assertEquals(Standing.COMPLETED, exam(Study(), "hiragana", 17).second.standing)
        val (partial, half) = exam(Study(), "hiragana", 15)
        assertEquals(Standing.PARTIAL, half.standing)
        assertTrue(half.open.isNotEmpty() && half.mistakes.size == 5 && half.reached.isEmpty())
        assertEquals(Standing.NEW, exam(Study(), "hiragana", 13).second.standing)
        assertTrue(exam(Study(), "hiragana", 13).second.open.isNotEmpty())

        // Only what went wrong is asked again.
        val again = teacher.startExam(partial, "hiragana", Random(4))
        assertTrue(again.running!!.questions in 8..15)
        assertTrue(again.running!!.pages.map { lessons.lessonOf((it as Page.Asked).question.card).id }.toSet() == half.open)
        assertEquals("a bad retest loses nothing", Standing.PARTIAL, play(again, today, Random(4)) { false }.second.standing)
        val (done, second) = play(again, today, Random(4)) { true }
        assertEquals(Standing.COMPLETED, second.standing)
        assertTrue(teacher.passed(done, "hiragana"))
        assertEquals("a worse try later keeps the mark", Standing.MASTERED, exam(mastered, "hiragana", 2).first.exams.getValue("hiragana").standing)
    }

    @Test
    fun `every lesson of the chapter is part of the exam`() = repeat(50) { n ->
        for (c in lessons.chapters) {
            val asked = teacher.startExam(Study(), c.id, Random(n)).running!!.pages.map { lessons.lessonOf((it as Page.Asked).question.card).id }
            assertEquals(c.lessons.map { it.id }.toSet(), asked.toSet())
        }
    }

    @Test
    fun `sentences only use what was taught, and every answer is explained`() {
        val problems = mutableListOf<String>()
        fun check(fine: Boolean, say: () -> String) { if (!fine) problems += say() }
        val chapter = lessons.chapter("being")
        val endings = listOf("じゃなかった", "じゃない", "だった", "だ")
        val from = mapOf("だ" to 0, "じゃない" to 1, "だった" to 2, "じゃなかった" to 3)
        val signs = mutableSetOf<Char>()
        val words = mutableSetOf("うん", "ううん")
        chapter.lessons.forEachIndexed { at, l ->
            words += l.words
            l.words.forEach { w -> check(lessons.needs(w) != null) { "$w cannot be read" }; check(lessons.words[w]?.meaning?.isNotBlank() == true) { "$w has no meaning" } }
            signs += l.cards.filter { it.length == 1 }.map { it[0] }
            for (card in l.cards.map(lessons::card)) {
                check(card.tasks.size >= 4) { "${card.id} has only ${card.tasks.size} exercises" }
                check(card.hint.isNotBlank() && card.sound.isNotBlank()) { "${card.id} has no hint" }
                for (t in card.tasks) {
                    check(t.right !in t.wrong && t.wrong.distinct().size == t.wrong.size && t.wrong.size >= 2) { "${t.show}: wrong answers" }
                    check(t.tell.length <= 120 && Kana.spells(t.kana)) { "${t.show}: ${t.kana} / ${t.tell}" }
                    // The next chapter teaches these little words. Until then no sentence may need them.
                    val japanese = listOf(t.show, t.right, t.kana) + t.wrong
                    for (text in japanese) for (part in text.split('、', '。', '？', '＿', ' ', '.').filter { p -> p.any { Kana.isHiragana(it) || it in '\u3400'..'\u9fff' } }) {
                        val ending = endings.firstOrNull { part.endsWith(it) && part != "ともだち" }
                        val word = part.removeSuffix(ending.orEmpty())
                        if (part != "だじゃない") ending?.let { check(from.getValue(it) <= at) { "${t.show}: $it is not taught in ${l.id}" } }
                        check(word.isEmpty() || part == "だじゃない" || word in words || word.all { it in signs || (l.id == "g6" && it in "人木山川水火魚石") }) { "${t.show}: $word is not taught in ${l.id}" }
                    }
                }
            }
        }
        val pool = chapter.lessons.flatMap { it.cards }.flatMap { lessons.card(it).tasks }
        assertTrue("${pool.size} exercises, ${pool.map { it.show to it.right }.distinct().size} different", pool.map { it.show to it.right }.distinct().size >= 100)
        assertEquals("", problems.joinToString("\n"))
        val (after, out) = exam(Study(), "being", 18)
        assertEquals(listOf("lesson.g1", "lesson.g2", "lesson.g3", "lesson.g4", "lesson.g5", "lesson.g6", "chapter.being").toSet(), out.reached.toSet())
        assertTrue("the words return as well", "w:ゆめ" in after.cards && after.words.size == chapter.lessons.flatMap { it.words }.distinct().size)
    }

    @Test
    fun `a question in between asks what is due and never something new`() {
        assertNull(teacher.occasion(Study(), today, Random(1)))
        var s = Study()
        repeat(3) { n -> s = play(teacher.startLesson(s, lessons.lessons[n].id, true, Random(n)), today, Random(n)) { true }.first }
        s = play(teacher.startLesson(s, "g2", true, Random(9)), today, Random(9)) { true }.first
        val due = s.copy(cards = s.cards + ("か" to s.cards.getValue("か").copy(due = today - 3)))
        repeat(200) { n ->
            assertEquals("か", teacher.occasion(due, today, Random(n))!!.card)
            val q = teacher.occasion(s, today, Random(n))!!
            assertTrue(q.card in s.cards && q.right in q.options && q.options.size >= 3 && q.ask != Ask.BUILD && q.ask != Ask.TYPE)
        }
        val q = teacher.occasion(due, today, Random(4))!!
        val (good, right) = teacher.answered(due, q, q.right, today)
        assertTrue(right.good && good.cards.getValue("か").due > today)
        val (bad, wrong) = teacher.answered(due, q, q.options.first { it != q.right }, today)
        assertTrue(!wrong.good && !wrong.tell.isNullOrBlank() && bad.cards.getValue("か").due == today + 1)
    }

    /** The generator checks that every word was taught. Here is what a player would stumble over. */
    @Test
    fun `the grammar chapters are complete, and every answer is explained`() {
        val problems = mutableListOf<String>()
        fun check(fine: Boolean, say: () -> String) { if (!fine) problems += say() }
        val chapters = lessons.chapters.filter { it.kind == Teaches.SENTENCES }
        assertEquals(listOf("being", "particles", "adjectives", "verbs", "places", "clauses", "polite", "questions", "joining", "doing", "conditions", "wishes", "giving", "made", "manners", "sure", "amounts", "letters"), chapters.map { it.id })
        val signs = mutableSetOf<Char>()
        for (c in chapters) for (l in c.lessons) {
            check(l.title.length <= 34 && l.scene.length <= 260 && l.rows.all { it.text.length <= 340 }) { "${l.id}: long text" }
            l.words.forEach { w -> check(lessons.words[w]?.meaning?.isNotBlank() == true && lessons.needs(w) != null) { "$w cannot be read or has no meaning" } }
            signs += l.cards.filter { it.length == 1 }.map { it[0] }
            for (card in l.cards.map(lessons::card)) {
                check(card.tasks.size >= 4 && card.hint.length in 10..200) { "${card.id}: ${card.tasks.size} exercises, hint of ${card.hint.length}" }
                for (t in card.tasks) {
                    val name = "${card.id} ${t.show}"
                    check(t.right !in t.wrong && t.wrong.distinct().size == t.wrong.size && t.wrong.size >= 2 && t.also.none { it in t.wrong }) { "$name: wrong answers" }
                    check(t.tell.length <= 120 && Kana.spells(t.kana)) { "$name: ${t.kana} / ${t.tell}" }
                    // The way a player answers: tile after tile, with nothing between them.
                    if (t.ask == Ask.BUILD) check(Question("x", t.ask, t.show, t.kana, t.right, t.wrong + t.tiles, also = t.also).let { it.accepts(t.tiles.joinToString("")) && !it.accepts(t.tiles.reversed().joinToString("")) || it.also.isNotEmpty() && it.accepts(t.tiles.joinToString("")) }) { "$name: cannot be answered" }
                    check((t.ask == Ask.BUILD) == t.tiles.isNotEmpty() && (t.tiles.isEmpty() || t.tiles.joinToString("") == t.right.replace(" ", ""))) { "$name: pieces" }
                    t.also.forEach { check(it.split(' ').sorted() == t.tiles.sorted() && it.split(' ').last() == t.tiles.last()) { "$name: $it" } }
                    (listOf(t.show, t.right) + t.wrong + t.tiles).forEach { text -> text.filter { it in '\u3400'..'\u9fff' }.forEach { check(it in signs) { "$name: $it is not taught yet" } } }
                    check(listOf(t.show, t.right).plus(t.wrong).none { "＿＿＿" in it || "  " in it || "。？" in it || "？。" in it }) { "$name: marks" }
                }
            }
        }
        assertEquals("", problems.joinToString("\n"))
        assertEquals("148 kanji", 148, signs.size)
        for (c in chapters.drop(1)) assertTrue("chapter.${c.id}" in exam(Study(), c.id, 20).second.reached)
        // Two orders of the same words are both right.
        val free = lessons.cards.values.flatMap { c -> c.tasks.filter { it.also.isNotEmpty() }.map { c to it } }
        assertTrue(free.isNotEmpty())
        val (card, t) = free.first()
        val q = Question(card.id, t.ask, t.show, t.kana, t.right, t.tiles + t.wrong, tell = t.tell, also = t.also)
        assertTrue(q.accepts(t.right) && q.accepts(t.also.first()) && !q.accepts(t.tiles.reversed().joinToString(" ")))
    }

    @Test
    fun `every fight skill has a question at the level of the player`() {
        fun known(vararg chapters: String) = chapters.fold(Study()) { s, c -> exam(s, c, 20).first }
        val kana = known("hiragana")
        val random = Random(4)
        assertNull(teacher.skill(Study(), Choice.WORD, today, random))
        assertNull("no sentences yet", teacher.skill(kana, Choice.COUNTER, today, random))
        val some = known("hiragana", "katakana", "being", "particles")
        val all = known(*lessons.chapters.map { it.id }.toTypedArray())
        for (s in listOf(some, all)) repeat(200) {
            val word = teacher.skill(s, Choice.WORD, today + 40, random)!!
            assertTrue(word.ask == Ask.MEANING || word.ask == Ask.WORD)
            val gap = teacher.skill(s, Choice.SHIELD, today, random)!!
            assertTrue("${gap.right}", gap.ask == Ask.GAP && gap.right in Teacher.LITTLE)
            assertTrue(teacher.skill(s, Choice.COUNTER, today, random)!!.let { it.ask == Ask.MEANING && ' ' in it.prompt })
            assertTrue(teacher.skill(s, Choice.SPELL, today, random)!!.ask == Ask.BUILD)
            assertTrue(teacher.seal(s, today, random)!!.let { it.card.length == 1 && it.right in it.options })
            assertTrue(teacher.reached(s).containsAll(listOf("chapter.particles")) && lessons.lessonOf(gap.card).id in s.lessons)
        }
        assertEquals("without kanji a word burns", Ask.MEANING, generateSequence { teacher.seal(teacher.meet(kana, "ねこ", today), today + 3, random) }.first { it.ask == Ask.MEANING }.ask)
    }

    @Test
    fun `stone doors name exactly one stone, at the level of the reader`() {
        val order = lessons.lessons.map { it.id }
        val seen = mutableSetOf<Int>()
        repeat(6000) { n ->
            val level = order.take(n % (order.size + 1)).toSet()
            val a = Locks.lock(SeededRandom(n * 7L), listOf(emptySet(), level), 1, 0, n % 2 == 0)
            assertEquals(a, Locks.lock(SeededRandom(n * 7L), listOf(emptySet(), level), 1, 0, n % 2 == 0))
            seen += Locks.tier(level)
            assertTrue("${a.clue} ${a.stones}", a.stones.size == 3 && a.right in 0..2 && a.reader == 1 && a.hands == 0)
            assertTrue(Kana.spells(a.clue) && a.words.all { lessons.words[it] != null })
            if (Locks.tier(level) > 0) assertTrue("${a.clue} for $level", a.words.filter { it != "ひだり" && it != "みぎ" }.all { w -> level.any { w in lessons.lesson(it).words } })
            // Somebody who reads the meaning finds one stone and not two.
            val fits = a.stones.indices.filter { i -> means(a.meaning, a.stones, i) }
            assertEquals("${a.clue} ${a.meaning} ${a.stones}", listOf(a.right), fits)
        }
        assertEquals((0..8).toSet(), seen)
    }

    /** Reads the English meaning of a door like a person. */
    private fun means(text: String, stones: List<Stone>, i: Int): Boolean = if (text.startsWith("If the ")) {
        val (first, second) = text.split(". ")
        val at = if ("on the left" in first) 0 else 2
        stones[i].thing in if (stones[at].colour == first.split(" ")[2]) first.substringAfter("key is the ") else second
    } else text.trim('.').split(". ").all { part ->
        val s = stones[i]
        val things = listOf("fish", "cat", "dog", "bird").filter { it in part }
        val colour = listOf("red", "blue", "white", "black").firstOrNull { it in part.replace("Neither", "") }
        when {
            " and " in part -> s.colour == colour && s.large == ("big" in part)
            "of the" in part -> { val at = if ("to the right" in part) i - 1 else i + 1; stones.getOrNull(at)?.let { it.thing == things[0] && it.colour == colour } == true && stones.count { it.thing == things[0] && it.colour == colour } == 1 }
            "not on the" in part -> if ("right" in part) i != 2 else i != 0
            "Neither" in part || part.startsWith("It is not the") -> s.thing !in things
            "not big" in part -> !s.large
            "The key is not" in part -> s.colour != colour
            else -> s.thing in things && (colour == null || s.colour == colour)
        }
    }

    /** Somebody who really forgets: the chance to know follows the forgetting curve. */
    @Test
    fun `ten months of learning stay small and keep what was learned`() {
        repeat(6) { n ->
            val random = Random(n)
            var s = Study()
            val load = mutableListOf<Int>()
            var asked = 0
            var known = 0
            for (day in today until today + 300) {
                if (random.nextInt(7) == 0) continue
                val before = s.cards
                assertTrue("only what is due is asked", teacher.due(s, day).all { s.cards.getValue(it).due <= day })
                var answers = 0
                while (teacher.due(s, day).isNotEmpty()) {
                    val memory = s.cards
                    s = play(teacher.startReview(s, day, random), day, random) { q ->
                        answers++
                        q.again || (random.nextDouble() < Fsrs.recall(memory.getValue(q.card), day)).also { asked++; if (it) known++ }
                    }.first
                }
                load += answers
                assertTrue(before.keys.all { it in s.cards })
                teacher.today(s, day).next?.let { l -> if (answers < 40) s = play(teacher.startLesson(s, l.id, false, random), day, random) { random.nextInt(10) > 0 }.first }
                    ?: lessons.chapters.firstOrNull { !teacher.passed(s, it.id) && it.lessons.all { l -> l.id in s.lessons } }?.let { s = play(teacher.startExam(s, it.id, random), day, random) { random.nextInt(20) > 0 }.first }
            }
            assertEquals(lessons.lessons.size, s.lessons.size)
            assertTrue("retention ${known * 100 / asked}", known * 100 / asked in 84..96)
            assertTrue("one day had ${load.max()} answers", load.max() < 110)
            assertTrue("later days are short: ${load.takeLast(30).average()}", load.takeLast(30).average() < 16)
            assertTrue(teacher.strong(s).size > 160)
        }
    }

    @Test
    fun `a review comes back on the right day`() {
        val random = Random(2)
        var s = play(teacher.startLesson(Study(), "h1", true, random), today, random) { true }.first
        assertEquals(0, teacher.due(s, today).size)
        assertEquals(0, teacher.due(s, today + 1).size)
        assertEquals("the first review after two days", 10, teacher.due(s, today + 2).size)
        s = play(teacher.startReview(s, today + 2, random), today + 2, random) { it.again || it.card != "か" }.first
        assertEquals("what was forgotten returns the next day", listOf("か"), teacher.due(s, today + 3))
        assertTrue(s.cards.getValue("か").shaky)
        val next = s.cards.getValue("い").due - (today + 2)
        assertTrue("the others wait longer: $next", next in 8..14)
        val slow = play(teacher.startReview(play(teacher.startLesson(Study(), "h1", true, random), today, random) { true }.first, today + 2, random), today + 2, random, seconds = 30) { true }.first
        assertTrue("a slow answer waits less", slow.cards.getValue("い").due < s.cards.getValue("い").due)
    }

    @Test
    fun `two signs that get mixed up are noticed and trained`() {
        var s = Study(lessons = setOf("h3", "h4"), trials = List(3) { Trial("ぬ", "め") } + List(5) { Trial("ね") })
        assertEquals("ぬ", teacher.mixed(s)!!.a)
        val random = Random(1)
        s = teacher.startDrill(s, listOf("ぬ", "め"), random)
        assertEquals(10, s.running!!.questions)
        assertTrue(s.running!!.pages.filterIsInstance<Page.Asked>().filter { it.question.ask == Ask.SIGN }.all { "ぬ" in it.question.options && "め" in it.question.options })
        assertNotNull("not settled by the start", teacher.mixed(s))
        s = play(s, today, random) { true }.first
        assertNull("ten good answers settle it", teacher.mixed(s))
        // The explanation names both signs.
        val q = Question("ぬ", Ask.SIGN, "nu", "ぬ", "ぬ", listOf("め", "ぬ", "ね"))
        val told = teacher.answer(Study(running = Quiz(QuizKind.DRILL, "x", "x", listOf(Page.Asked(q)), 1)), "め", 2, today, random).running!!.verdict!!.tell!!
        assertTrue(told, "ぬ is nu" in told && "that is me" in told && "loop" in told)
    }

    @Test
    fun `words from the world return the next day`() {
        teacher.meanings = mapOf("いのしし" to "Wild boar", "かわ" to "River", "もり" to "Forest", "はい" to "Yes")
        var s = Study()
        listOf("いのしし", "かわ", "もり", "はい").forEach { s = teacher.meet(s, it, today) }
        assertEquals(s, teacher.meet(s, "かわ", today + 5))
        assertEquals(0, teacher.due(s, today).size)
        assertEquals(4, teacher.due(s, today + 1).size)
        val random = Random(1)
        s = play(teacher.startReview(s, today + 1, random), today + 1, random) { true }.first
        assertEquals(0, teacher.due(s, today + 2).size)
    }

    @Test
    fun `what was read wrong in the world returns tomorrow`() {
        val s = play(teacher.startLesson(Study(), "h1", true, Random(1)), today, Random(1)) { true }.first
        assertEquals(listOf("え"), teacher.due(teacher.read(s, "いえ", good = false, today), today + 1))
        assertEquals("reading right before the day changes nothing", s.cards, teacher.read(s, "いえ", good = true, today).cards)
        assertTrue(teacher.read(s, "いえ", good = true, today + 2).cards.getValue("え").due > today + 5)
        assertEquals("unknown signs are not touched", s.cards, teacher.read(s, "ほん", good = false, today).cards)
    }

    @Test
    fun `the newest setting wins between two devices`() {
        val phone = Study(shares = false, settled = 5)
        assertFalse(Study.merge(Study(), phone).shares)
        assertTrue(Study.merge(phone, Study(shares = true, settled = 9)).shares)
    }

    @Test
    fun `latin letters disappear once the signs were taught`() {
        val s = Study(lessons = setOf("h1", "h2"))
        assertTrue(teacher.canRead(s, "いし"))
        assertFalse(teacher.canRead(s, "かわ"))
        assertFalse("a long vowel is its own lesson", teacher.canRead(Study(lessons = setOf("h1", "h2", "h3", "h4", "h5")), "ありがとう"))
        assertTrue(teacher.canRead(Study(lessons = lessons.chapter("hiragana").lessons.map { it.id }.toSet()), "ありがとう"))
    }

    @Test
    fun `two devices join their work without a question`() {
        val random = Random(5)
        val base = play(teacher.startLesson(Study(), "h1", true, random), today, random) { true }.first
        val phone = play(teacher.startReview(base, today + 2, random), today + 2, random) { true }.first
        val computer = play(teacher.startLesson(base, "h2", true, random), today + 1, random) { true }.first.let { teacher.write(it, "あ", "an apple", null, 5) }
        val joined = Study.merge(phone, computer)
        assertEquals(joined, Study.merge(computer, phone).copy(trials = joined.trials))
        assertEquals(joined, Study.merge(joined, phone).copy(trials = joined.trials))
        assertEquals(setOf("h1", "h2"), joined.lessons)
        assertEquals(phone.cards["い"], joined.cards["い"])
        assertEquals("an apple", joined.notes.getValue("あ").text)
        assertEquals(joined, Study.read(Study.write(joined)))
        assertNull(Study.read("{\"version\":99}")); assertNull(Study.read("nonsense"))
        val open = teacher.startLesson(base, "h3", false, random)
        assertEquals("an interrupted lesson survives", open, Study.read(Study.write(open)))
    }

    @Test
    fun `the week starts on Monday`() {
        // 29 December 2026 is a Tuesday.
        assertEquals(20_815L, teacher.monday(20_816))
        assertEquals(20_815L, teacher.monday(20_815))
        assertEquals(20_815L, teacher.monday(20_821))
        assertEquals(listOf(true, false, true, false, false, false, false), teacher.week(Study(days = mapOf(20_815L to 3, 20_817L to 1, 20_822L to 4)), 20_818))
    }

    // ---- Puzzles

    @Test
    fun `old stones say whole sentences, and three of them never say the same`() {
        for (id in listOf("joining", "conditions", "doing", "wishes", "giving", "made", "manners", "sure", "amounts", "letters")) {
            val chapter = lessons.chapter(id)
            val crossing = Crossing(lessons, id)
            assertTrue(id, chapter.lessons.count { lessons.inscriptions(it).size >= 3 } >= 3)
            repeat(300) { n ->
                val all = chapter.lessons.map { it.id }.toSet()
                val levels = listOf(listOf(all), listOf(all, setOf(chapter.lessons[2].id)), listOf(emptySet(), all))[n % 3]
                var s = crossing.start(n * 17L, levels)
                var rounds = 0
                while (!s.over) {
                    val j = s.junction
                    assertTrue(++rounds <= 12 && j.target in j.signs && j.signs.distinct().size == 3 && !j.meaning.isNullOrBlank() && "Politely" !in j.meaning)
                    assertTrue(lessons.cardOf(j.target)!!.let { c -> lessons.lessonOf(c.id).id in levels[s.reader] })
                    s = crossing.resolve(s, if (n % 4 == 0) 0 else j.signs.indexOf(j.target)).state
                }
                assertEquals(6, s.seen.distinct().size)
            }
            val taught = exam(Study(), id, 20).first
            val sentence = lessons.inscriptions(chapter.lessons[2]).first().right
            val card = lessons.cardOf(sentence)!!.id
            assertTrue("a mistake brings its topic back", teacher.read(taught, sentence, good = false, today + 1).cards.getValue(card).due < taught.cards.getValue(card).due)
        }
        assertEquals(lessons.version, lessons.version("hiragana"))
        assertTrue(lessons.version("joining") != lessons.version("conditions"))
    }

    @Test
    fun `every line on the scroll can be read with the lessons about if and must`() {
        val taught = lessons.lessons.takeWhile { it.id != "e27" }.flatMap { it.words }.toSet()
        val all = (0 until 100).flatMap { form -> (Hue.entries + null).flatMap { hue -> Ladle.entries.map { Scrolls.write(Verse(hue, it, form)) } } }.distinct()
        all.forEach { assertTrue(it.kana, Kana.spells(it.kana) && it.meaning.endsWith(".") && it.kana.endsWith("。")) }
        assertEquals("the same sentence never means two things", all.size, all.map { it.kana }.distinct().size)
        for (w in listOf("しお", "いれる", "まぜる", "みず", "ひ", "つける", "まつ", "まず", "しずか", "あかい", "あおい", "しろい", "くろい", "とき")) assertTrue(w, w in taught)
        println("${all.size} lines, for example ${all.random(Random(2))}")
    }

    @Test
    fun `before a duel everybody says one thing, and it means the move they lean towards`() {
        val every = lessons.lessons.map { it.id }.toSet()
        assertEquals((0..9).toList(), Stances.tiers(every))
        for (tier in 0..9) for (v in Stances.VERBS) {
            val said = (0L until 60).map { Stances.say(v.move, tier, SeededRandom(it)) }.distinct()
            // The meaning names the right move last, or rules out the other two.
            said.forEach { s ->
                val named = Stances.VERBS.filter { it.english in s.meaning }
                assertTrue(s.meaning, if (named.size == 1) named[0] == v else if (v !in named) named.size == 2 && s.meaning.split("do not").size == 3 else s.meaning.lastIndexOf(v.english) == named.maxOf { s.meaning.lastIndexOf(it.english) })
                assertTrue(s.text, Regex("[ぁ-んー。、 ]+").matches(s.text) && s.text.endsWith("。"))
            }
        }
        // A beginner gets single words, and somebody at the end nearly never does.
        assertTrue((0L until 50).all { Stances.say(Choice.GUARD, setOf("h1"), SeededRandom(it)).text == "まもる。" })
        assertTrue((0L until 400).count { Stances.say(Choice.GUARD, every, SeededRandom(it)).text == "まもる。" } < 40)
    }

    @Test
    fun `a contest asks twelve questions and explains nothing before its end`() {
        assertEquals(null, teacher.startContest(Study(), "c", "Twelve words", 12, 10, Random(1)))
        for (known in listOf(listOf("h1"), lessons.lessons.map { it.id }.take(30))) {
            val cards = known.flatMap { lessons.lesson(it).cards }
            val before = Study(lessons = known.toSet(), cards = cards.associateWith { Fsrs.review(null, Grade.GOOD, 0) })
            var s = teacher.startContest(before, "c", "Twelve words", 12, 40, Random(3))!!
            val right = List(12) { it % 4 != 3 }
            right.forEach { good ->
                val q = (s.running!!.page as Page.Asked).question
                s = teacher.answer(s, if (good) q.right else q.options.firstOrNull { !q.accepts(it) } ?: "x", 2, 40, Random(4))
                assertEquals(null, s.running!!.verdict)
            }
            val (after, ended) = teacher.finish(s, 40)!!
            assertEquals(right, ended.marks)
            assertEquals(3, ended.mistakes.size)
            assertTrue(ended.mistakes.all { !it.tell.isNullOrBlank() })
            assertEquals(null, after.running)
            assertTrue("What went wrong comes back soon", after.cards.values.any { it.due <= 41 })
        }
    }

    @Test
    fun `two people at very different levels solve the same puzzle`() {
        val crossing = Crossing(lessons, "hiragana")
        val all = lessons.chapter("hiragana").lessons.map { it.id }.toSet()
        val groups = listOf(listOf(setOf("h1")), listOf(all), listOf(setOf("h1"), all), listOf(emptySet(), setOf("h1", "h2")), listOf(emptySet(), emptySet()), listOf(all, all))
        repeat(1500) { n ->
            val levels = groups[n % groups.size]
            val random = Random(n)
            var one = crossing.start(n * 31L, levels)
            var two = crossing.start(n * 31L, levels)
            val readers = mutableSetOf<Int>()
            var rounds = 0
            while (!one.over) {
                assertTrue(++rounds <= 12)
                assertEquals(one.checksum(), two.checksum())
                val j = one.junction
                assertTrue("$j", j.target in j.signs && j.signs.distinct().size == 3 && j.signs.map(Kana::romaji).distinct().size == 3)
                readers += one.reader
                val level = levels[one.reader].ifEmpty { setOf("h1") }
                assertTrue("seat ${one.reader} cannot read $j", j.signs.all { lessons.needs(it)!!.all { l -> l in level } })
                val pick = if (random.nextInt(3) == 0) random.nextInt(3) else j.signs.indexOf(j.target)
                one = crossing.resolve(one, pick).state
                two = crossing.resolve(two, pick).state
            }
            assertEquals(6, one.seen.distinct().size)
            assertTrue(crossing.seats(one).isEmpty())
            if (levels.count { it.isNotEmpty() } == 2) assertEquals("both get to read", 2, readers.size)
            if (levels == groups[3]) assertEquals("the beginner guides", setOf(1), readers)
        }
        assertEquals(6, generateSequence(crossing.start(5, listOf(all))) { if (it.over) null else crossing.resolve(it, it.junction.signs.indexOf(it.junction.target)).state }.last().passed)
    }
}
