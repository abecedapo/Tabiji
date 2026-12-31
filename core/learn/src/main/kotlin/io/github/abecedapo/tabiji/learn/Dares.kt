package io.github.abecedapo.tabiji.learn

import kotlin.random.Random

/** The small challenges of a day. Each of them is another way to use the same words and signs. */
enum class DareKind(val title: String, val text: String) {
    SCRAMBLE("Letters in the wind", "The wind has mixed up some words. Put their signs back in order."),
    TRIVIA("Quick questions", "Somebody wants to know what you know. Choose what a word means."),
    MEMORY("A row to remember", "You see a row of signs for a moment. Then you put it back together."),
    TYPING("Fast fingers", "Words come flying. Type how they sound before they land."),
    SENTENCE("Holes in the page", "Mice were here. Say what the sentences mean, and what is missing."),
}

/** How hard a challenge is. The player chooses it, and more is at stake with every level. */
enum class DareLevel(val title: String, val questions: Int, /** So many mistakes are forgiven. */ val spare: Int, /** Percent of the usual time. */ val time: Int, val xp: Int, val coins: Int) {
    EASY("Easy", 5, 2, 150, 15, 10),
    MEDIUM("Medium", 7, 1, 100, 25, 20),
    HARD("Hard", 9, 0, 70, 40, 35),
}

/** Five challenges for one day. Everybody has the same ones, and nobody has to choose what to ask. */
class Dares(private val teacher: Teacher) {
    private val lessons = teacher.lessons

    /** Each kind once a day, in another order. */
    fun of(day: Long): List<DareKind> = DareKind.entries.shuffled(Random(day))

    /** Whether somebody knows enough for them. */
    fun open(study: Study): Boolean = signs(study).size >= LEAST

    /**
     * The questions of one challenge. [Challenge.seconds] is null where one may think. For a row to remember, the
     * prompt is the row itself, and the seconds are how long it is shown.
     */
    fun questions(study: Study, kind: DareKind, level: DareLevel, day: Long, random: Random): List<Challenge> {
        val seen = mutableSetOf<String>()
        return generateSequence { one(study, kind, level, day, random) }.filterNot { it.question.prompt in seen && random.nextInt(8) > 0 }.onEach { seen += it.question.prompt }.take(level.questions).toList()
    }

    private fun one(study: Study, kind: DareKind, level: DareLevel, day: Long, random: Random): Challenge {
        val words = words(study)
        fun timed(q: Question) = Challenge(q, maxOf(3, Battle.seconds(q) * level.time / 100), tiles = if (q.ask == Ask.BUILD) teacher.tiles(q) else 0)
        return when (kind) {
            DareKind.MEMORY -> row(study, 3 + level.ordinal + random.nextInt(2), level, random)
            DareKind.TYPING -> timed(words.filter { teacher.canRead(study, it) }.randomOrNull(random)?.let { teacher.word(it, listOf(it), random) } ?: sign(study, random, typed = true))
            DareKind.SCRAMBLE -> words.filter { teacher.canRead(study, it) && teacher.pieces(it).size in 2..(3 + 2 * level.ordinal) }.randomOrNull(random)?.let { w ->
                val pieces = teacher.pieces(w)
                Challenge(Question(teacher.signOf(w), Ask.BUILD, teacher.meaning(w).ifEmpty { Kana.romaji(w) }, w, w, generateSequence { pieces.shuffled(random) }.first { it != pieces || pieces.distinct().size == 1 }, Kana.romaji(w)), tiles = pieces.size)
            } ?: row(study, 3, level, random)
            DareKind.SENTENCE -> teacher.written(study, day, random) { it.ask == Ask.GAP || it.ask == Ask.MEANING && ' ' in it.kana }?.let { Challenge(it) } ?: trivia(study, words, random)
            DareKind.TRIVIA -> trivia(study, words, random).let { if (level == DareLevel.EASY) it else timed(it.question) }
        }
    }

    private fun trivia(study: Study, words: List<String>, random: Random): Challenge =
        Challenge(words.randomOrNull(random)?.takeIf { random.nextInt(5) > 0 }?.let { teacher.met(study, it, if (random.nextBoolean()) Ask.MEANING else Ask.WORD, random) } ?: sign(study, random, typed = false))

    private fun sign(study: Study, random: Random, typed: Boolean): Question {
        val id = signs(study).random(random)
        return if (typed) Question(id, Ask.TYPE, id, id, Kana.romaji(id)) else teacher.ask(id, if (random.nextBoolean()) Ask.SOUND else Ask.SIGN, lessons.lessonOf(id), random)
    }

    private fun row(study: Study, length: Int, level: DareLevel, random: Random): Challenge {
        val row = signs(study).shuffled(random).take(length)
        val word = row.joinToString("")
        return Challenge(Question(row.last(), Ask.BUILD, word, word, word, generateSequence { row.shuffled(random) }.first { it != row }), maxOf(2, length * level.time / 100), tiles = row.size)
    }

    /** Single signs that the player has learned. */
    private fun signs(study: Study) = study.cards.keys.filter { id -> lessons.cards[id]?.let { !it.written && !it.rule && it.all.size == 1 && id.length == 1 } == true }

    /** Words that were met or belong to a finished lesson, and that have a meaning. */
    private fun words(study: Study) = (study.cards.keys.filter { it.startsWith(Teacher.WORD) }.map { it.removePrefix(Teacher.WORD) } + lessons.lessons.filter { it.id in study.lessons }.flatMap { it.words })
        .distinct().filter { ' ' !in it && teacher.meaning(it).isNotEmpty() && Kana.spells(it) }

    private fun Teacher.word(kana: String, pool: List<String>, random: Random): Question = if (kana in lessons.words) word(kana, Ask.TYPE, pool, random) else Question(Teacher.WORD + kana, Ask.TYPE, kana, kana, Kana.romaji(kana), meaning = meaning(kana))

    companion object {
        const val A_DAY = 5
        private const val LEAST = 6
    }
}
