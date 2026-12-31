package io.github.abecedapo.tabiji.learn

import kotlin.random.Random

/** What waits today. */
data class Today(val due: Int, val next: Lesson?, val weak: List<String>, val mixed: LookAlike?, val studied: Boolean)

/** A learner as others see them, for puzzles and for help between friends. */
data class Level(val lessons: Set<String>, val strong: Set<String>)

/**
 * One engine decides every question in the game. Like the rules of the world it keeps nothing:
 * a study goes in, a changed study comes out. [day] is always the player's own calendar day.
 */
class Teacher(val lessons: Lessons) {

    // ---- What is known

    /** Whether the player can read this without Latin letters: every sign was taught. */
    fun canRead(study: Study, kana: String): Boolean {
        val parts = kana.filter { Kana.isHiragana(it) || Kana.isKatakana(it) }
        return parts.isNotEmpty() && lessons.needs(parts)?.all { it in study.lessons } == true
    }

    /** A sign that sits: taught, answered several times and expected to last for weeks. */
    fun strong(study: Study): Set<String> = study.cards.filter { (id, m) -> id in lessons.cards && !m.shaky && m.stability >= STRONG }.keys

    fun level(study: Study) = Level(study.lessons, strong(study))

    fun standing(study: Study, chapter: String): Standing = study.exams[chapter]?.standing ?: Standing.NEW
    fun passed(study: Study, chapter: String): Boolean = standing(study, chapter) >= Standing.COMPLETED

    /** Milestones that were reached so far, in the words that quests use. */
    fun reached(study: Study): Set<String> =
        study.lessons.map { "lesson.$it" }.toSet() + study.pages.keys.map { "story.$it" } + lessons.chapters.filter { passed(study, it.id) }.map { "chapter.${it.id}" }

    fun due(study: Study, day: Long): List<String> = study.cards.filter { (id, m) -> m.due <= day && known(id) }.entries
        // Overdue and weak first, then what is most likely forgotten.
        .sortedWith(compareByDescending<Map.Entry<String, Memory>> { it.value.shaky }.thenBy { Fsrs.recall(it.value, day) }.thenBy { it.key }).map { it.key }

    private fun known(id: String) = id in lessons.cards || id.removePrefix(WORD) in lessons.words || id.startsWith(WORD)

    /** Signs that keep going wrong. */
    fun weak(study: Study): List<String> = study.cards.filter { (id, m) -> id in lessons.cards && m.wrong >= 2 && (m.shaky || m.wrong * 3 > m.right) }
        .entries.sortedByDescending { it.value.wrong }.map { it.key }.take(10)

    /** A pair that was mixed up three times in its last twenty answers. */
    fun mixed(study: Study): LookAlike? = study.trials.asReversed().mapNotNull { t -> t.taken?.let { lessons.lookAlike(t.card, it) } }.distinct().firstOrNull { p ->
        // Six right ones in a row settle it.
        study.trials.filter { it.card == p.a || it.card == p.b }.takeLast(20).let { t -> t.count { it.taken == p.a || it.taken == p.b } >= 3 && t.takeLast(6).any { it.taken != null } }
    }

    fun today(study: Study, day: Long) = Today(
        due(study, day).size,
        lessons.chapters.firstOrNull { c -> !passed(study, c.id) }?.lessons?.firstOrNull { it.id !in study.lessons },
        weak(study), mixed(study), (study.days[day] ?: 0) > 0,
    )

    /** Study days of the calendar week that [day] belongs to, Monday first. */
    fun week(study: Study, day: Long): List<Boolean> = monday(day).let { m -> List(7) { (study.days[m + it] ?: 0) > 0 } }

    /** 1 January 1970 was a Thursday. */
    fun monday(day: Long): Long = day - (day + 3).mod(7L)

    // ---- Words from the world

    /** A word met in a talk is asked again from the next day on. */
    fun meet(study: Study, kana: String, day: Long): Study {
        val id = WORD + kana
        if (id in study.cards) return study
        return study.copy(words = study.words + (kana to day), cards = study.cards + (id to Fsrs.review(null, Grade.GOOD, day).copy(due = day + 1)))
    }

    /** A word was read somewhere in the world. A mistake brings its sign back tomorrow, a right one counts if it was due anyway. */
    fun read(study: Study, kana: String, good: Boolean, day: Long): Study = noted(study, if (kana.endsWith('。')) lessons.cardOf(kana)?.id ?: return study else signOf(kana), good, day)

    private fun noted(study: Study, id: String, good: Boolean, day: Long): Study {
        val m = study.cards[id]
        val cards = when {
            !good && id in study.cards -> study.cards + (id to Fsrs.review(m, Grade.AGAIN, day))
            good && m != null && m.due <= day -> study.cards + (id to Fsrs.review(m, Grade.GOOD, day))
            else -> study.cards
        }
        return study.copy(cards = cards, days = study.days + (day to (study.days[day] ?: 0) + 1))
    }

    /** A word stands for its last joined sign, or else for its last sign. */
    internal fun signOf(kana: String): String =
        kana.windowed(2, 1, true).mapNotNull { w -> lessons.forms[w]?.id?.takeIf { w.length == 2 } }.lastOrNull() ?: kana.mapNotNull { lessons.forms[it.toString()]?.id }.last()

    /**
     * A question in the middle of something else, or null for somebody who has learned nothing yet.
     * First what is overdue, then what is shaky, then anything that was taught. Its answer goes to [noted].
     */
    fun occasion(study: Study, day: Long, random: Random): Question? {
        val known = study.cards.keys.filter { it in lessons.cards || it.removePrefix(WORD) in study.words }
        val id = due(study, day).firstOrNull() ?: known.filter { study.cards.getValue(it).shaky }.randomOrNull(random) ?: known.randomOrNull(random) ?: return null
        val card = lessons.cards[id] ?: return met(study, id.removePrefix(WORD), if (random.nextBoolean()) Ask.MEANING else Ask.WORD, random)
        // Nobody types or builds a word with a fish on the line.
        return if (card.written) exercise(card, card.tasks.filter { it.ask != Ask.BUILD }.random(random), random)
        else ask(id, if (random.nextBoolean()) Ask.SOUND else Ask.SIGN, lessons.lessonOf(id), random)
    }

    internal fun known(study: Study) = study.cards.keys.filter { it in lessons.cards || it.startsWith(WORD) }

    internal fun first(study: Study, from: List<String>, day: Long, random: Random): String? =
        from.filter { study.cards.getValue(it).due <= day }.minByOrNull { Fsrs.recall(study.cards.getValue(it), day) } ?: from.filter { study.cards.getValue(it).shaky }.randomOrNull(random) ?: from.randomOrNull(random)

    internal fun written(study: Study, day: Long, random: Random, fits: (Exercise) -> Boolean): Question? {
        val id = first(study, known(study).filter { id -> lessons.cards[id]?.tasks.orEmpty().any(fits) }, day, random) ?: return null
        return lessons.card(id).let { c -> exercise(c, c.tasks.filter(fits).random(random), random) }
    }

    /** The answer to an [occasion]. It counts for the schedule like a word that was read in the world. */
    fun answered(study: Study, q: Question, given: String, day: Long): Pair<Study, Verdict> {
        val good = q.accepts(given)
        return noted(study, q.card, good, day) to Verdict(good, given, q.right, if (good) null else explain(q, given, if (good) null else cardFor(q, given)))
    }

    // ---- Beginning

    /** With [skip] the explanations are left out, for somebody who knows this already. */
    fun startLesson(study: Study, id: String, skip: Boolean, random: Random): Study {
        val lesson = lessons.lesson(id)
        if (lessons.teaches(id) == Teaches.SENTENCES) return begin(study, QuizKind.LESSON, id, lesson.title, sentences(lesson, skip, random))
        val pages = buildList {
            if (!skip) add(Page.Say(lesson.scene))
            for (row in lesson.rows) {
                if (!skip) {
                    add(Page.Say(row.text, row.cards.flatMap { c -> lessons.card(c).let { if (it.rule) it.samples.take(2).map { s -> s.kana } else it.all } }))
                    if (row.each) row.cards.forEach { add(Page.Show(it)) }
                }
                // Small rows ask every sign both ways, long lists of joined signs ask a few of each.
                row.cards.shuffled(random).forEach { add(Page.Asked(ask(it, Ask.SOUND, lesson, random))) }
                row.cards.shuffled(random).forEach { add(Page.Asked(ask(it, Ask.SIGN, lesson, random))) }
            }
            val words = lesson.words.shuffled(random).take(WORDS)
            words.forEachIndexed { i, w -> add(Page.Asked(word(w, if (i % 3 == 2) Ask.BUILD else if (study.typing) Ask.TYPE else Ask.SOUND, lesson.words, random))) }
        }
        return begin(study, QuizKind.LESSON, id, lesson.title, pages)
    }

    /** Explanations, then exercises for every topic, then the new words once more. */
    private fun sentences(lesson: Lesson, skip: Boolean, random: Random): List<Page> = buildList {
        if (!skip) add(Page.Say(lesson.scene))
        for (row in lesson.rows) {
            if (!skip) {
                add(Page.Say(row.text, row.words))
                row.cards.forEach { add(Page.Show(it)) }
            }
            val each = TASKS / row.cards.size.coerceAtMost(TASKS)
            addAll(row.cards.map(lessons::card).flatMap { c -> c.tasks.shuffled(random).take(each).map { Page.Asked(exercise(c, it, random)) } }.shuffled(random))
        }
        // A kanji is its own word, so asking for both would be the same question twice.
        lesson.words.filter { w -> lesson.cards.none { lessons.card(it).sound == w } }.shuffled(random).take(TASKS / 2).forEachIndexed { i, w -> add(Page.Asked(vocable(w, if (i % 2 == 0) Ask.MEANING else Ask.WORD, lesson, random))) }
    }

    fun startReview(study: Study, day: Long, random: Random): Study {
        val pages = due(study, day).take(REVIEW).map { Page.Asked(review(study, it, random)) }
        return if (pages.isEmpty()) study else begin(study, QuizKind.REVIEW, "review", "Review", pages)
    }

    /** All lessons of the chapter, or after a partial pass only the open ones. */
    fun startExam(study: Study, chapter: String, random: Random): Study {
        val c = lessons.chapter(chapter)
        val open = study.exams[chapter]?.takeIf { it.standing == Standing.PARTIAL }?.open.orEmpty()
        val topics = c.lessons.filter { open.isEmpty() || it.id in open }
        val count = if (open.isEmpty()) EXAM else maxOf(RETEST, topics.size * 3)
        val pages = List(count) { topics[it % topics.size] }.groupBy { it }.flatMap { (lesson, times) ->
            if (c.kind == Teaches.SENTENCES) return@flatMap lesson.cards.map(lessons::card).flatMap { card -> card.tasks.map { exercise(card, it, random) } }.shuffled(random).take(times.size)
            // Every second question of a lesson is a word, so single signs alone are not enough.
            val cards = lesson.cards.shuffled(random)
            val words = lesson.words.shuffled(random)
            List(times.size) { i ->
                if (i % 2 == 1) word(words[(i / 2) % words.size], if (i % 4 == 1) Ask.SOUND else Ask.BUILD, lesson.words, random)
                else ask(cards[(i / 2) % cards.size], if (i % 4 == 0) Ask.SOUND else Ask.SIGN, lesson, random)
            }
        }.shuffled(random).map { Page.Asked(it) }
        return begin(study, QuizKind.EXAM, chapter, "${c.title} exam", pages)
    }

    /** A short training for signs that get mixed up or keep going wrong. [id] says where it began. */
    fun startDrill(study: Study, cards: List<String>, random: Random, id: String = "drill", title: String = "Training"): Study {
        lessons.lookAlike(cards.getOrElse(0) { "" }, cards.getOrElse(1) { "" })?.takeIf { cards.size == 2 }?.let { pair -> apart(study, pair, random)?.let { return begin(study, QuizKind.DRILL, id, title, it) } }
        if (cards.any { it.startsWith(WORD) }) {
            val words = cards.map { it.removePrefix(WORD) }.filter { meaning(it).isNotEmpty() }.take(6)
            if (words.isEmpty()) return study
            return begin(study, QuizKind.DRILL, id, title, List(maxOf(8, words.size * 2)) { i -> Page.Asked(met(study, words[i % words.size], if (i / words.size % 2 == 0) Ask.MEANING else Ask.WORD, random)) })
        }
        val asked = cards.filter { it in lessons.cards }.take(6)
        if (asked.isEmpty()) return study
        val pages = asked.map { Page.Show(it) } + List(maxOf(10, asked.size * 2)) { i ->
            val card = asked[i % asked.size]
            Page.Asked(ask(card, if (i / asked.size % 2 == 0) Ask.SOUND else Ask.SIGN, lessons.lessonOf(card), random, prefer = asked))
        }.shuffled(random)
        return begin(study, QuizKind.DRILL, id, title, pages)
    }

    /** Sentences in which both of two little words are offered, and only one is right. Null if they are no little words. */
    private fun apart(study: Study, pair: LookAlike, random: Random): List<Page>? {
        val (a, b) = listOf(pair.a, pair.b).map { it.removePrefix("g:") }
        val fits = known(study).mapNotNull { lessons.cards[it] }.flatMap { c -> c.tasks.filter { it.ask == Ask.GAP && (it.right == a && b in it.wrong || it.right == b && a in it.wrong) }.map { c to it } }
        if (fits.size < 3 || !pair.a.startsWith("g:")) return null
        // Both halves in turn, so nobody gets through with one answer for everything.
        val (first, second) = fits.shuffled(random).partition { it.second.right == a }
        val mixed = List(maxOf(first.size, second.size)) { listOfNotNull(first.getOrNull(it), second.getOrNull(it)) }.flatten().take(10).shuffled(random)
        return listOf(Page.Say(pair.tell)) + mixed.map { (c, e) -> Page.Asked(exercise(c, e, random)) }
    }

    /** A page to read, and three questions about it. */
    fun startStory(study: Study, id: String, random: Random): Study {
        val story = lessons.story(id)
        return begin(study, QuizKind.STORY, id, story.title, listOf(Page.Read(id)) + story.asks.map { Page.Asked(Question(STORY + id, Ask.TOLD, it.ask, "", it.right, (it.wrong.shuffled(random).take(3) + it.right).shuffled(random))) })
    }

    /** Words and sentences to understand by ear. First what is due, then what the eyes know best. Null with too little to ask. */
    fun startListening(study: Study, day: Long, random: Random, count: Int = HEARD): Study? {
        val can = study.cards.keys.filter(::audible)
        if (can.size < 4) return null
        val due = can.filter { (study.ears[it]?.due ?: Long.MAX_VALUE) <= day }.sortedBy { Fsrs.recall(study.ears.getValue(it), day) }
        val new = can.filter { it !in study.ears }.sortedByDescending { study.cards.getValue(it).stability }.take(count * 2).shuffled(random)
        val rest = can.filter { it in study.ears && it !in due }.sortedBy { study.ears.getValue(it).due }
        val order = (due.take(count * 3 / 4) + new.take(count) + due.drop(count * 3 / 4) + rest).distinct().take(count)
        return begin(study, QuizKind.LISTENING, "listening", "Listening", order.shuffled(random).map { Page.Asked(heard(study, it, random)) })
    }

    private fun heard(study: Study, id: String, random: Random): Question {
        val card = lessons.cards[id] ?: return met(study, id.removePrefix(WORD), Ask.MEANING, random).copy(ask = Ask.HEAR)
        return exercise(card, card.tasks.filter { it.ask == Ask.MEANING && ' ' in it.kana }.random(random), random).copy(ask = Ask.HEAR)
    }

    /** Twelve questions from everything that was taught, first what is overdue. [id] names the day. Null for somebody who has learned nothing yet. */
    fun startContest(study: Study, id: String, title: String, count: Int, day: Long, random: Random): Study? {
        val all = known(study)
        if (all.isEmpty()) return null
        val late = due(study, day).take(count / 3)
        val order = late + (all - late.toSet()).shuffled(random)
        return begin(study, QuizKind.CONTEST, id, title, List(count) { order[it % order.size] }.shuffled(random).map { Page.Asked(review(study, it, random)) })
    }

    private fun begin(study: Study, kind: QuizKind, id: String, title: String, pages: List<Page>) =
        study.copy(running = Quiz(kind, id, title, pages, pages.count { it is Page.Asked }))

    fun stop(study: Study): Study = study.copy(running = null)

    // ---- Questions

    internal fun ask(id: String, ask: Ask, lesson: Lesson, random: Random, prefer: List<String> = emptyList()): Question {
        val card = lessons.card(id)
        if (card.written) return exercise(card, card.tasks.random(random), random)
        if (card.rule) {
            val s = card.samples.random(random)
            val right = Kana.romaji(s.kana)
            val near = card.samples.filter { it != s }.map { it.kana }
            return if (ask == Ask.SIGN) Question(id, Ask.SIGN, right, s.kana, s.kana, (near.shuffled(random).take(2) + short(s.kana) + s.kana).distinct().shuffled(random), lessons.words[s.kana]?.meaning)
            else Question(id, Ask.SOUND, s.kana, s.kana, right, (s.wrong + right).shuffled(random), lessons.words[s.kana]?.meaning)
        }
        val form = card.all.random(random)
        val sound = Kana.romaji(form)
        val others = distractors(form, lesson, prefer, random)
        return if (ask == Ask.SIGN) Question(id, Ask.SIGN, sound, form, form, (others.take(3) + form).shuffled(random))
        else Question(id, Ask.SOUND, form, form, sound, (others.map(Kana::romaji).distinct().filter { it != sound }.take(3) + sound).shuffled(random))
    }

    internal fun exercise(card: LearnCard, e: Exercise, random: Random) =
        Question(card.id, e.ask, e.show, e.kana, e.right, (e.wrong + e.tiles.ifEmpty { listOf(e.right) }).shuffled(random), e.meaning, tell = e.tell, also = e.also)

    /** The same word without its long vowel or stop, the mistake that beginners make. */
    private fun short(kana: String): String = kana.replaceFirst("っ", "").replaceFirst("ッ", "").replaceFirst("ー", "").let { if (it != kana) it else kana.removeRange(kana.length / 2, kana.length / 2 + 1) }

    /** Wrong answers that make sense: look-alikes first, then signs of the same lesson. */
    private fun distractors(form: String, lesson: Lesson, prefer: List<String>, random: Random): List<String> {
        val sound = Kana.romaji(form)
        val here = lesson.rows.flatMap { it.cards }.map(lessons::card).filter { !it.rule }.flatMap { it.all }
        val chapter = lessons.chapterOf(lesson.id).lessons.takeWhile { it.id != lesson.id }.flatMap { it.cards }.map(lessons::card).filter { !it.rule && it.forms.isEmpty() }.map { it.id }
        val alike = lessons.lookAlikes(form).filter { it in here || it in chapter }
        val sibling = lessons.forms[form]?.all.orEmpty()
        return (prefer.filter { it in lessons.forms } + alike.shuffled(random).take(2) + sibling.shuffled(random).take(1) + here.shuffled(random) + chapter.shuffled(random))
            .distinct().filter { it != form && Kana.romaji(it) != sound }.distinctBy(Kana::romaji)
    }

    internal fun word(kana: String, ask: Ask, pool: List<String>, random: Random): Question {
        val v = lessons.words.getValue(kana)
        val card = signOf(kana)
        val near = pool.filter { it != kana && Kana.romaji(it) != v.romaji }.shuffled(random).sortedBy { kotlin.math.abs(it.length - kana.length) }
        return when (ask) {
            Ask.BUILD -> Question(card, Ask.BUILD, v.romaji, kana, kana, tiles(kana, pool, random), v.meaning)
            Ask.TYPE -> Question(card, Ask.TYPE, kana, kana, v.romaji, meaning = v.meaning)
            Ask.MEANING -> Question(WORD + kana, Ask.MEANING, kana, kana, v.meaning, (near.take(3).map { lessons.words.getValue(it).meaning } + v.meaning).distinct().shuffled(random))
            else -> Question(card, Ask.SOUND, kana, kana, v.romaji, (near.take(3).map(Kana::romaji) + v.romaji).shuffled(random), v.meaning)
        }
    }

    /** The signs of the word and a few that do not belong. */
    internal fun tiles(kana: String, pool: List<String>, random: Random): List<String> {
        val own = pieces(kana)
        val other = pool.shuffled(random).flatMap(::pieces).filter { it !in own }.distinct().take(maxOf(2, 6 - own.size))
        return (own + other).shuffled(random)
    }

    /** Small signs stay with the one before them. */
    fun pieces(kana: String): List<String> = kana.fold(listOf()) { all, c ->
        if (c in "ゃゅょャュョァィェォ" && all.isNotEmpty()) all.dropLast(1) + (all.last() + c) else all + c.toString()
    }

    /** The tiles that the right answer is made of. Sentences come in whole words, words in single signs. */
    fun tiles(q: Question): Int = lessons.cards[q.card]?.tasks?.firstOrNull { it.ask == Ask.BUILD && it.right == q.right }?.tiles?.size ?: pieces(q.kana).size

    private fun review(study: Study, id: String, random: Random): Question {
        val m = study.cards.getValue(id)
        if (id in lessons.cards) {
            // Alternates between both directions. Once a sign sits, words take over now and then.
            val turn = (m.right + m.wrong) % 3
            val lesson = lessons.lessonOf(id)
            val fits = if (m.stability > 5 && turn == 2 && !lessons.card(id).written) lesson.words.filter { w -> lessons.card(id).all.any { it in w } } else emptyList()
            return when {
                fits.isNotEmpty() -> word(fits.random(random), if (study.typing) Ask.TYPE else Ask.BUILD, lesson.words, random).copy(card = id)
                study.typing && turn == 1 && !lessons.card(id).rule && !lessons.card(id).written -> lessons.card(id).all.random(random).let { Question(id, Ask.TYPE, it, it, Kana.romaji(it)) }
                else -> ask(id, if (turn == 1) Ask.SIGN else Ask.SOUND, lesson, random)
            }
        }
        val kana = id.removePrefix(WORD)
        return met(study, kana, if (m.right % 2 == 0) Ask.MEANING else Ask.WORD, random)
    }

    /** Meanings of the words from the world, set by the game because their texts live there. */
    var meanings: Map<String, String> = emptyMap()

    internal fun met(study: Study, kana: String, ask: Ask, random: Random): Question {
        val meaning = meaningOf(kana)
        val others = (study.words.keys.shuffled(random) + lessons.words.keys.filter { canRead(study, it) }.shuffled(random)).distinct()
            .filter { it != kana && meaningOf(it) != meaning && meaningOf(it).isNotEmpty() }.distinctBy(::meaningOf)
            .ifEmpty { lessons.words.keys.take(8) }
        return if (ask == Ask.WORD) Question(WORD + kana, Ask.WORD, meaning, kana, kana, (others.take(3) + kana).shuffled(random))
        else Question(WORD + kana, Ask.MEANING, kana, kana, meaning, (others.take(3).map(::meaningOf) + meaning).shuffled(random))
    }

    /** A new word of a lesson, with the others of that lesson beside it. */
    private fun vocable(kana: String, ask: Ask, lesson: Lesson, random: Random): Question {
        val meaning = lessons.words.getValue(kana).meaning
        val before = lessons.chapters.filter { it.kind == Teaches.SENTENCES }.flatMap { it.lessons }.takeWhile { it.id != lesson.id }.flatMap { it.words }
        val others = (lesson.words.shuffled(random) + before.shuffled(random))
            .distinct().filter { it != kana && lessons.words.getValue(it).meaning != meaning }.take(3)
        return if (ask == Ask.WORD) Question(WORD + kana, Ask.WORD, meaning, kana, kana, (others + kana).shuffled(random))
        else Question(WORD + kana, Ask.MEANING, kana, kana, meaning, (others.map { lessons.words.getValue(it).meaning } + meaning).shuffled(random))
    }

    fun meaning(kana: String): String = meaningOf(kana)

    private fun meaningOf(kana: String): String = meanings[kana] ?: lessons.words[kana]?.meaning.orEmpty()

    // ---- Answering

    /** Judges the answer to the current question. In an exam the explanation waits until the end. */
    fun answer(study: Study, given: String, seconds: Int, day: Long, random: Random): Study {
        val quiz = study.running ?: return study
        val q = (quiz.page as? Page.Asked)?.question ?: return study
        if (quiz.verdict != null) return study
        val good = q.accepts(given)
        val taken = if (good) null else cardFor(q, given)
        val verdict = Verdict(good, given, q.right, if (good) null else explain(q, given, taken))
        // A little word in a gap stands for its own topic, whichever sentence it was in.
        val little = if (q.ask == Ask.GAP) "g:${q.right}".takeIf { it in lessons.cards } else null
        val topic = if (quiz.kind == QuizKind.EXAM) lessons.lessonOf(q.card).id else null
        val now = quiz.copy(
            good = quiz.good + if (good) 1 else 0, bad = quiz.bad + if (good) 0 else 1,
            missed = if (good) quiz.missed else quiz.missed + (q.card to (quiz.missed[q.card] ?: 0) + 1),
            topics = if (topic == null) quiz.topics else quiz.topics + (topic to (quiz.topics[topic] ?: listOf(0, 0)).let { listOf(it[0] + 1, it[1] + if (good) 1 else 0) }),
            mistakes = if (good || !quiz.kind.silent) quiz.mistakes else quiz.mistakes + verdict,
            marks = if (quiz.kind == QuizKind.CONTEST) quiz.marks + good else quiz.marks,
            verdict = verdict,
        )
        // The first answer of a review decides when the topic returns. Lessons and exams decide at their end.
        val cards = if (quiz.kind == QuizKind.REVIEW && !q.again) {
            val before = study.cards[q.card]
            study.cards + (q.card to Fsrs.review(before, if (!good) Grade.AGAIN else if (seconds > SLOW) Grade.HARD else Grade.GOOD, day))
        } else if (quiz.kind == QuizKind.CONTEST) noted(study, q.card, good, day).cards else study.cards
        val after = study.copy(
            running = now, cards = cards,
            days = study.days + (day to (study.days[day] ?: 0) + 1),
            trials = if (q.card in lessons.cards) (study.trials + Trial(little ?: q.card, taken)).takeLast(TRIALS) else study.trials,
            ears = if (q.ask == Ask.HEAR && !q.again) study.ears + (q.card to Fsrs.review(study.ears[q.card], if (good) Grade.GOOD else Grade.AGAIN, day)) else study.ears,
        )
        return if (quiz.kind.silent) turn(after, random) else after
    }

    /** Goes on to the next page. A question that went wrong comes back a little later. */
    fun turn(study: Study, random: Random): Study {
        val quiz = study.running ?: return study
        val page = quiz.page ?: return study
        var rest = quiz.pages.drop(1)
        if (page is Page.Asked && !quiz.kind.silent) {
            val verdict = quiz.verdict ?: return study
            if (!verdict.good) rest = rest.toMutableList().apply {
                val q = page.question
                add(minOf(3, size), Page.Asked(q.copy(again = true, options = q.options.shuffled(random))))
            }
        }
        return study.copy(running = quiz.copy(pages = rest, verdict = null))
    }

    /** Null while there are pages left. */
    fun finish(study: Study, day: Long): Pair<Study, Ended>? {
        val quiz = study.running?.takeIf { it.pages.isEmpty() } ?: return null
        val asked = quiz.good + quiz.bad
        val missed = quiz.missed.keys.toList()
        val free = study.copy(running = null)
        return when (quiz.kind) {
            QuizKind.LESSON -> {
                val lesson = lessons.lesson(quiz.id)
                val cards = lesson.cards.associateWith { id ->
                    val grade = when (quiz.missed[id] ?: 0) { 0 -> Grade.GOOD; 1 -> Grade.HARD; else -> Grade.AGAIN }
                    // Repeating a lesson never throws away what is known better already.
                    study.cards[id]?.takeIf { it.stability > 5 && grade != Grade.AGAIN } ?: Fsrs.review(null, grade, day)
                }
                taught(free.copy(cards = study.cards + cards, lessons = study.lessons + quiz.id), listOf(lesson), day) to
                    Ended(quiz.kind, quiz.id, quiz.title, quiz.good * 100 / maxOf(1, asked), quiz.good, quiz.bad, missed = missed, reached = if (quiz.id in study.lessons) emptyList() else listOf("lesson.${quiz.id}"))
            }
            QuizKind.EXAM -> examined(free, quiz, day)
            QuizKind.STORY -> {
                val before = study.pages[quiz.id]
                // Every mistake was one of the first tries.
                val score = (quiz.questions - quiz.missed.values.sum()).coerceAtLeast(0) * 100 / maxOf(1, quiz.questions)
                free.copy(pages = study.pages + (quiz.id to Reading(maxOf(score, before?.best ?: 0), (before?.times ?: 0) + 1, day))) to
                    Ended(quiz.kind, quiz.id, quiz.title, score, quiz.good, quiz.bad, reached = if (before == null) listOf("story.${quiz.id}") else emptyList())
            }
            else -> free to Ended(quiz.kind, quiz.id, quiz.title, quiz.good * 100 / maxOf(1, asked), quiz.good, quiz.bad, mistakes = quiz.mistakes, missed = missed, marks = quiz.marks)
        }
    }

    /** The words of a sentence lesson return like words that were met in the world. */
    internal fun taught(study: Study, from: List<Lesson>, day: Long): Study =
        from.filter { lessons.teaches(it.id) == Teaches.SENTENCES }.flatMap { it.words }.distinct().fold(study) { s, w -> meet(s, w, day) }

    /** Whoever passes knows the chapter: its signs and words enter the schedule, spread over some weeks, and its lessons are done. */
    private fun known(study: Study, chapter: Chapter, missed: Set<String>, day: Long, spread: Int = 12, from: Int = 0): Study {
        val signs = chapter.lessons.flatMap { it.cards }.filter { it !in study.cards }
        val cards = signs.mapIndexed { i, id ->
            val m = Fsrs.review(null, if (id in missed) Grade.HARD else Grade.EASY, day)
            id to if (id in missed) m else m.copy(due = day + 3 + (from + i) % spread)
        }.toMap()
        val before = study.copy(cards = study.cards + cards, lessons = study.lessons + chapter.lessons.map { it.id })
        val after = taught(before, chapter.lessons, day)
        val words = (after.cards.keys - before.cards.keys).toList()
        return after.copy(cards = after.cards + words.mapIndexed { i, id -> id to after.cards.getValue(id).copy(due = day + 1 + (from + i) % spread) })
    }

    /**
     * The end of a final exam. Somebody who [won] it has finished the chapter, whatever was open before. The second
     * value names the milestones, and for a lost one the lessons where most went wrong.
     */
    fun sat(study: Study, chapter: String, won: Boolean, marks: List<Pair<String, Boolean>>, day: Long): Pair<Study, List<String>> {
        val c = lessons.chapter(chapter)
        val before = study.exams[chapter] ?: ExamRecord()
        val score = marks.count { it.second } * 100 / maxOf(1, marks.size)
        val standing = if (!won) before.standing else if (score >= lessons.mastered) Standing.MASTERED else Standing.COMPLETED
        val best = maxOf(standing, before.standing)
        val record = ExamRecord(best, maxOf(score, before.score), if (best == Standing.PARTIAL) before.open else emptySet(), before.tries + 1)
        val after = study.copy(exams = study.exams + (chapter to record)).let { if (won) known(it, c, marks.filter { m -> !m.second }.map { m -> m.first }.toSet(), day) else it }
        if (won) return after to (reached(after) - reached(study)).toList()
        val weak = marks.filter { !it.second && it.first in lessons.cards }.groupingBy { lessons.lessonOf(it.first).id }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
        return after to weak
    }

    // ---- Finding the place to begin

    /** A few questions about a chapter, each from another lesson, to see whether somebody knows it. */
    fun probe(chapter: Chapter, random: Random): List<Question> {
        val all = (startExam(Study(), chapter.id, random).running!!.pages + startExam(Study(), chapter.id, random).running!!.pages).map { (it as Page.Asked).question }.filter { it.options.size > 2 && it.ask != Ask.BUILD && it.ask != Ask.TYPE }
        val apart = all.distinctBy { lessons.lessonOf(it.card).id }
        return (apart + (all - apart.toSet())).distinctBy { it.prompt }.take(PROBE)
    }

    /** The first [count] chapters are known, without a lesson and without an exam. */
    fun place(study: Study, count: Int, day: Long): Study = lessons.chapters.take(count).filter { !passed(study, it.id) }.fold(study) { s, c ->
        // The more somebody knows already, the longer it may take until all of it was asked once.
        known(s.copy(exams = s.exams + (c.id to ExamRecord(Standing.COMPLETED, lessons.completed, tries = s.exams[c.id]?.tries ?: 0))), c, emptySet(), day, spread = 12 + 4 * count, from = s.cards.size)
    }

    private fun examined(study: Study, quiz: Quiz, day: Long): Pair<Study, Ended> {
        val chapter = lessons.chapter(quiz.id)
        val before = study.exams[quiz.id] ?: ExamRecord()
        val score = quiz.good * 100 / maxOf(1, quiz.good + quiz.bad)
        val retest = before.standing == Standing.PARTIAL
        val failed = quiz.topics.filter { (_, t) -> t[1] < t[0] }.keys
        val standing = when {
            score >= lessons.mastered && !retest -> Standing.MASTERED
            score >= lessons.completed -> Standing.COMPLETED
            // A retest that goes wrong keeps what was passed before.
            retest || score >= lessons.partial -> Standing.PARTIAL
            else -> Standing.NEW
        }
        val best = maxOf(standing, before.standing)
        val record = ExamRecord(best, maxOf(score, if (retest) 0 else before.score), if (best == Standing.PARTIAL) failed else emptySet(), before.tries + 1)
        val passed = standing >= Standing.COMPLETED
        val after = study.copy(exams = study.exams + (quiz.id to record)).let { if (passed) known(it, chapter, quiz.missed.keys, day) else it }
        val reached = (reached(after) - reached(study)).toList()
        return after to Ended(quiz.kind, quiz.id, quiz.title, score, quiz.good, quiz.bad, standing, record.open.ifEmpty { if (passed) emptySet() else failed }, quiz.mistakes, quiz.missed.keys.toList(), reached)
    }

    /**
     * Whether a right answer still makes the hero stronger today. A topic counts once a day, wherever it was asked,
     * so nobody grows by answering the same question again and again.
     */
    fun counts(study: Study, q: Question, day: Long): Pair<Study, Branch?> {
        val key = q.card + when (q.ask) { Ask.HEAR -> " heard"; Ask.TOLD -> " ${q.prompt}"; else -> "" }
        if (key in study.counted.on(day)) return study to null
        return study.copy(counted = study.counted.with(day, listOf(key))) to branch(q.card, q.ask)
    }

    // ---- Explaining

    /** Which card the wrong answer belongs to, if it is one that can be compared. */
    private fun cardFor(q: Question, given: String): String? = when (q.ask) {
        Ask.SIGN -> lessons.forms[given]?.id
        Ask.SOUND, Ask.TYPE -> if (q.kana.length > 2) null else lessons.forms.keys.firstOrNull { Kana.isKatakana(it[0]) == Kana.isKatakana(q.kana[0]) && Kana.romaji(it) == given }?.let { lessons.forms.getValue(it).id }
        Ask.GAP -> "g:$given".takeIf { it in lessons.cards && "g:${q.right}" in lessons.cards }
        else -> null
    }

    private fun explain(q: Question, given: String, taken: String?): String {
        q.tell?.let { return it }
        if (q.ask == Ask.TOLD) return "The right answer is: ${q.right}."
        val sound = Kana.romaji(q.kana)
        if (q.ask == Ask.MEANING || q.ask == Ask.WORD || q.ask == Ask.HEAR) return "${q.kana} means: ${meaningOf(q.kana).lowercase()}."
        if (q.kana.length > 2 || (q.kana.length == 2 && q.kana !in lessons.forms)) return "${q.kana} is $sound." + (q.meaning?.let { " It means: ${it.lowercase()}." } ?: "")
        val alike = taken?.let { lessons.lookAlike(q.card, it) }
        val other = when {
            q.ask == Ask.SIGN && given in lessons.forms -> " You chose $given, that is ${Kana.romaji(given)}."
            taken != null -> " You said ${Kana.romaji(given(taken, given))}, that is ${given(taken, given)}."
            else -> ""
        }
        return "${q.kana} is $sound.$other " + (alike?.tell ?: lessons.card(q.card).hint)
    }

    /** The form of a card that sounds like [sound]. */
    private fun given(card: String, sound: String): String = lessons.card(card).all.firstOrNull { Kana.romaji(it) == sound } ?: lessons.card(card).all.first()

    fun write(study: Study, card: String, text: String, by: String?, at: Long): Study {
        val clean = text.trim().take(NOTE)
        return study.copy(notes = if (clean.isEmpty()) study.notes - card else study.notes + (card to Note(clean, by, at)))
    }

    companion object {
        const val WORD = "w:"
        /** The little words that a shield can be made of. */
        val LITTLE = setOf("は", "も", "が", "を", "に", "へ", "で", "の", "と", "な", "か", "さん", "から", "けど", "ので")
        const val WORDS = 6
        const val TASKS = 8
        const val REVIEW = 20
        const val EXAM = 20
        const val PROBE = 5
        /** So many of them have to be right. By guessing that happens once in sixty times. */
        const val PROBED = 4
        const val RETEST = 8
        const val STRONG = 21.0
        const val SLOW = 12
        const val TRIALS = 200
        const val NOTE = 140
        const val HEARD = 8
    }
}
