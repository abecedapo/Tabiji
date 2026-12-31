package io.github.abecedapo.tabiji.learn

import io.github.abecedapo.tabiji.rules.Direction
import kotlin.random.Random

/** Something new, shown before it is asked for the first time. */
data class Teach(
    val card: String,
    val face: String,
    val sound: String?,
    val meaning: String? = null,
    /** The explanation, for the first of a row, or how to remember it. */
    val text: String? = null,
    /** A few words that belong to it. */
    val samples: List<String> = emptyList(),
    val lesson: String = "",
)

/** One question in a fight. */
data class Challenge(
    val question: Question,
    /** Time for it, or null if one may think for as long as one likes. */
    val seconds: Int? = null,
    val teach: Teach? = null,
    /** How many tiles the answer has. */
    val tiles: Int = 0,
)

/**
 * Everything that a fight teaches and asks. The whole curriculum runs through it: every fight brings a few new things of
 * the current lesson, shows them once and asks for them right away. To strike one answers a question, without a clock.
 * To block one reads something in time, mostly by typing how it sounds. What is due or went wrong comes first.
 */
class Battle(private val teacher: Teacher) {
    private val lessons = teacher.lessons

    // ---- What comes next

    /** The first chapter that is not finished yet. */
    fun chapter(study: Study): Chapter? = lessons.chapters.firstOrNull { !teacher.passed(study, it.id) }

    /** The lesson that fights teach at the moment, or null while a chapter only has to settle. */
    fun lesson(study: Study): Lesson? = chapter(study)?.lessons?.firstOrNull { it.id !in study.lessons }

    /** What the next new thing costs of the room that one fight has for new things. Sentences and kanji take more. */
    fun effort(study: Study): Int = if (lesson(study)?.let { lessons.teaches(it.id) } == Teaches.SENTENCES) 2 else 1

    /** The next sign or rule, together with its first question. */
    fun next(study: Study, random: Random): Challenge? {
        val lesson = lesson(study) ?: return null
        val row = lesson.rows.firstOrNull { r -> r.cards.any { it !in study.cards } } ?: return null
        val card = lessons.card(row.cards.first { it !in study.cards })
        val question = if (card.written) (card.tasks.filter { it.ask == Ask.MEANING || it.ask == Ask.SOUND }.ifEmpty { card.tasks.filter { it.ask != Ask.BUILD } }.ifEmpty { card.tasks }).random(random).let { teacher.exercise(card, it, random) }
        else teacher.ask(card.id, Ask.SOUND, lesson, random)
        val opens = card.id == row.cards.first()
        val teach = Teach(
            card.id, card.face, card.sound.takeIf { it.isNotBlank() }, text = if (opens) row.text else card.hint, lesson = lesson.title,
            samples = if (card.rule) card.samples.take(3).map { it.kana } else if (card.written) emptyList() else card.all.drop(1),
        )
        return Challenge(question, teach = teach, tiles = if (question.ask == Ask.BUILD) teacher.tiles(question) else 0)
    }

    /** A word that can be read already and was never met. A few of them join every day. */
    fun word(study: Study, day: Long, random: Random): Challenge? {
        if (study.words.values.count { it == day } >= A_DAY) return null
        val word = lessons.lessons.filter { it.id in study.lessons }.asReversed().flatMap { it.words }.firstOrNull { Teacher.WORD + it !in study.cards && teacher.canRead(study, it) && teacher.meaning(it).isNotEmpty() } ?: return null
        return Challenge(teacher.met(study, word, Ask.MEANING, random), teach = Teach(Teacher.WORD + word, word, Kana.romaji(word), teacher.meaning(word)))
    }

    /** The first answer to something new. From now on it is known, and it comes back when it is due. */
    fun learned(study: Study, teach: Teach, good: Boolean, day: Long): Study {
        val grade = if (good) Grade.GOOD else Grade.AGAIN
        val seen = if (teach.card.startsWith(Teacher.WORD)) teacher.meet(study, teach.face, day) else study
        return seen.copy(cards = seen.cards + (teach.card to Fsrs.review(null, grade, day)))
    }

    /** A lesson is finished once everything in it was shown. Also says which milestones were reached. */
    fun finished(study: Study, day: Long): Pair<Study, List<String>> {
        val done = chapter(study)?.lessons.orEmpty().filter { l -> l.id !in study.lessons && l.cards.all { it in study.cards } }
        if (done.isEmpty()) return study to emptyList()
        val now = teacher.taught(study.copy(lessons = study.lessons + done.map { it.id }), done, day)
        return now to (teacher.reached(now) - teacher.reached(study)).toList()
    }

    // ---- The final exam

    /** The chapter whose lessons are all done, and that only waits for its exam. */
    fun ready(study: Study): Chapter? = chapter(study)?.takeIf { c -> c.lessons.all { it.id in study.lessons } }

    /**
     * Every question of a final exam, in turns from all lessons. It is harder than any other fight: there is a clock on
     * everything, most answers are typed or put together, and what is offered beside the right answer looks like it.
     */
    fun exam(chapter: Chapter, random: Random): List<Challenge> {
        val script = chapter.kind == Teaches.SCRIPT
        val decks = chapter.lessons.map { lesson ->
            val all = if (script) {
                val words = lesson.words.shuffled(random).map { w -> if (random.nextInt(3) == 0) teacher.word(w, Ask.BUILD, chapter.lessons.flatMap { it.words }, random) else teacher.word(w, Ask.TYPE, lesson.words, random) }
                val signs = lesson.cards.shuffled(random).map { id -> if (random.nextInt(3) == 0 || lessons.card(id).rule) teacher.ask(id, Ask.SIGN, lesson, random) else lessons.card(id).all.random(random).let { f -> type(id, f) } }
                words.zip(signs).flatMap { (w, s) -> listOf(w, s) }
            } else lesson.cards.map(lessons::card).flatMap { c -> c.tasks.map { teacher.exercise(c, it, random) } }.shuffled(random).sortedBy { if (it.ask == Ask.MEANING) 1 else 0 }.let { hard ->
                // Two out of three ask for Japanese, and one for what it means.
                val (easy, rest) = hard.partition { it.ask == Ask.MEANING || it.ask == Ask.SOUND }
                rest.chunked(2).zip(easy.map { listOf(it) } + List(rest.size) { emptyList() }).flatMap { (a, b) -> a + b }.ifEmpty { easy }
            }
            all.ifEmpty { lesson.cards.map { teacher.ask(it, Ask.SOUND, lesson, random) } }
        }
        return (0 until LONGEST).map { i -> decks[i % decks.size].let { it[(i / decks.size) % it.size] } }.chunked(decks.size).flatMap { it.shuffled(random) }
            .map { q -> Challenge(q, exact(q), tiles = if (q.ask == Ask.BUILD) teacher.tiles(q) else 0) }
    }

    /** The clock of an exam. Putting words in order takes longer than choosing. */
    private fun exact(q: Question): Int = when (q.ask) { Ask.TYPE -> 4 + Kana.beats(q.kana).size * 3 / 2; Ask.BUILD -> 12 + 4 * teacher.tiles(q); else -> 8 + q.prompt.length / 4 + q.options.sumOf { it.length } / 20 }

    // ---- What is asked

    /** A question for a hit. [hard] is how many percent of them are about sentences and kanji, for those who know any. Null for somebody who knows nothing yet. */
    fun strike(study: Study, day: Long, random: Random, hard: Int): Challenge? {
        // A chapter whose lessons are all done settles before the next one begins.
        if (random.nextInt(100) < SETTLE) settling(study)?.let { cards -> return ask(cards.random(random), random) }
        if (random.nextInt(100) < hard) sentence(study, day, random)?.let { return Challenge(it, tiles = if (it.ask == Ask.BUILD) teacher.tiles(it) else 0) }
        val known = teacher.known(study)
        val words = known.filter { it.startsWith(Teacher.WORD) && teacher.meaning(it.removePrefix(Teacher.WORD)).isNotEmpty() }
        val signs = known.filter { lessons.cards[it]?.written == false }
        return if (words.isNotEmpty() && (signs.isEmpty() || random.nextInt(100) >= SIGNS)) {
            val id = teacher.first(study, words, day, random)!!
            Challenge(teacher.met(study, id.removePrefix(Teacher.WORD), if (random.nextBoolean()) Ask.MEANING else Ask.WORD, random))
        } else teacher.first(study, signs, day, random)?.let { ask(it, random) }
    }

    /** Everything of the chapter that waits for its last right answers. */
    private fun settling(study: Study): List<String>? = chapter(study)?.takeIf { c -> c.lessons.all { it.id in study.lessons } }?.lessons?.flatMap { it.cards }?.filter { it in study.cards }?.ifEmpty { null }

    private fun ask(id: String, random: Random): Challenge {
        val q = teacher.ask(id, if (random.nextBoolean()) Ask.SOUND else Ask.SIGN, lessons.lessonOf(id), random)
        return Challenge(q, tiles = if (q.ask == Ask.BUILD) teacher.tiles(q) else 0)
    }

    /**
     * What has to be read to block a blow: a word to type, or a sign to understand if the blow is [written].
     * Longer words come once the shorter ones are known.
     */
    fun ward(study: Study, day: Long, random: Random, written: Boolean): Challenge {
        if (written) sign(study, day, random)?.let { return Challenge(it, seconds(it)) }
        val known = teacher.known(study)
        val own = known.filter { it.startsWith(Teacher.WORD) && typed(study, it.removePrefix(Teacher.WORD)) }
        val pool = lessons.words.keys.filter { typed(study, it) }
        val signs = known.filter { lessons.cards[it]?.let { c -> !c.written && !c.rule } == true }
        val q = when {
            own.isNotEmpty() && random.nextInt(3) > 0 -> teacher.first(study, own, day, random)!!.let { type(it, it.removePrefix(Teacher.WORD)) }
            pool.isNotEmpty() && (signs.isEmpty() || random.nextInt(4) > 0) -> pool.random(random).let { teacher.word(it, Ask.TYPE, listOf(it), random) }
            signs.isNotEmpty() -> teacher.first(study, signs, day, random)!!.let { id -> type(id, lessons.card(id).all.random(random)) }
            // Only for somebody who comes to a fight as a guest and has never seen a sign.
            else -> return next(study, random) ?: Challenge(type("あ", "あ"), 20)
        }
        return Challenge(q, seconds(q))
    }

    /** The call before a heavy blow. Whoever hears it has to know where the blow comes from. */
    fun call(call: String, direction: Direction): Challenge =
        Question("", Ask.MEANING, call, call, direction.english, Direction.entries.map { it.english }).let { Challenge(it, if ('。' in call) 14 else 9) }

    private fun sentence(study: Study, day: Long, random: Random): Question? {
        val build = random.nextInt(5) == 0
        return teacher.written(study, day, random) { if (build) it.ask == Ask.BUILD else it.ask != Ask.BUILD && it.ask != Ask.TYPE }
    }

    /** A kanji, or null for somebody who has learned none. */
    private fun sign(study: Study, day: Long, random: Random): Question? {
        val signs = teacher.known(study).filter { id -> id.length == 1 && lessons.cards[id]?.written == true }
        val card = lessons.card(teacher.first(study, signs, day, random) ?: return null)
        return teacher.exercise(card, card.tasks.filter { it.ask == Ask.MEANING || it.ask == Ask.SOUND }.random(random), random)
    }

    /** Short enough to type while something jumps at you, and written the way it is spoken. */
    private fun typed(study: Study, kana: String) = kana.length in 2..7 && kana.all { Kana.isHiragana(it) || Kana.isKatakana(it) } && teacher.canRead(study, kana) && kana !in listOf("こんにちは", "こんばんは")

    private fun type(card: String, kana: String) = Question(card, Ask.TYPE, kana, kana, Kana.romaji(kana), meaning = teacher.meaning(kana).ifEmpty { null })

    companion object {
        /** New words that fights add in one day. */
        const val A_DAY = 12

        /** No exam needs more questions than this. */
        private const val LONGEST = 80
        private const val SETTLE = 60
        private const val SIGNS = 40

        fun seconds(q: Question): Int = if (q.ask == Ask.TYPE) 5 + 2 * Kana.beats(q.kana).size else 10 + q.prompt.length / 4
    }
}

val Direction.english: String get() = when (this) { Direction.LEFT -> "From the left"; Direction.RIGHT -> "From the right"; Direction.ABOVE -> "From above" }
