package io.github.abecedapo.tabiji.learn

import io.github.abecedapo.tabiji.rules.Direction
import kotlin.random.Random

/** One question in a fight. */
data class Challenge(
    val question: Question,
    /** Time for it, or null if one may think for as long as one likes. */
    val seconds: Int? = null,
    /** Something new is told before it is asked. */
    val hint: String? = null,
    /** How many tiles the answer has. */
    val tiles: Int = 0,
)

/**
 * Everything that a fight asks. To strike one answers a question about words and sentences, without a clock. To block
 * one reads something in time, mostly by typing how it sounds. What is due comes first, so a fight is also a review,
 * and somebody who has learned nothing yet gets the first words and signs together with their answers.
 */
class Battle(private val teacher: Teacher) {
    private val lessons = teacher.lessons

    /**
     * A question for a hit. [hard] is how many percent of them are about sentences and kanji, for those who know any.
     * [told] is what this fight has explained already.
     */
    fun strike(study: Study, day: Long, random: Random, hard: Int, told: Set<String> = emptySet()): Challenge {
        if (random.nextInt(100) < hard) sentence(study, day, random)?.let { return Challenge(it, tiles = if (it.ask == Ask.BUILD) teacher.tiles(it) else 0) }
        val known = teacher.known(study)
        val words = known.filter { it.startsWith(Teacher.WORD) && teacher.meaning(it.removePrefix(Teacher.WORD)).isNotEmpty() }
        val signs = known.filter { lessons.cards[it]?.written == false }
        val fresh = fresh(study, day)
        return when {
            fresh.isNotEmpty() && told.none { it in lessons.words } && (words.size < FEW || random.nextInt(100) < NEW) -> fresh.first().let { w ->
                Challenge(teacher.met(study, w, Ask.MEANING, random), hint = "$w: ${teacher.meaning(w)}")
            }
            words.isNotEmpty() && (signs.isEmpty() || random.nextInt(100) >= SIGNS) -> {
                val id = teacher.first(study, words, day, random)!!
                Challenge(teacher.met(study, id.removePrefix(Teacher.WORD), if (random.nextBoolean()) Ask.MEANING else Ask.WORD, random))
            }
            signs.isNotEmpty() -> teacher.first(study, signs, day, random)!!.let { Challenge(teacher.ask(it, if (random.nextBoolean()) Ask.SOUND else Ask.SIGN, lessons.lessonOf(it), random)) }
            else -> beginning(random).let { (id, lesson) -> Challenge(teacher.ask(id, Ask.SOUND, lesson, random), hint = hint(id, told)) }
        }
    }

    /**
     * What has to be read to block a blow: a word to type, or a sign to understand if the blow is [written].
     * Longer words come once the shorter ones are known.
     */
    fun ward(study: Study, day: Long, random: Random, written: Boolean, told: Set<String> = emptySet()): Challenge {
        if (written) sign(study, day, random)?.let { return Challenge(it, seconds(it)) }
        val known = teacher.known(study)
        val own = known.filter { it.startsWith(Teacher.WORD) && typed(study, it.removePrefix(Teacher.WORD)) }
        val pool = lessons.words.keys.filter { typed(study, it) }
        val signs = known.filter { lessons.cards[it]?.let { c -> !c.written && !c.rule } == true }
        val q = when {
            own.isNotEmpty() && random.nextInt(3) > 0 -> teacher.first(study, own, day, random)!!.let { type(it, it.removePrefix(Teacher.WORD)) }
            pool.isNotEmpty() && (signs.isEmpty() || random.nextInt(4) > 0) -> pool.random(random).let { teacher.word(it, Ask.TYPE, listOf(it), random) }
            signs.isNotEmpty() -> teacher.first(study, signs, day, random)!!.let { id -> type(id, lessons.card(id).all.random(random)) }
            else -> beginning(random).let { (id, _) -> return type(id, id).let { Challenge(it, seconds(it), hint(id, told)) } }
        }
        return Challenge(q, seconds(q))
    }

    /** The call before a heavy blow. Whoever hears it has to know where the blow comes from. */
    fun call(call: String, direction: Direction): Challenge =
        Question("", Ask.MEANING, call, call, direction.english, Direction.entries.map { it.english }).let { Challenge(it, if ('。' in call) 14 else 9) }

    /** A right answer to something new makes it a word that is known, and it comes back in the reviews. */
    fun met(study: Study, q: Question, day: Long): Study =
        q.card.removePrefix(Teacher.WORD).takeIf { q.card.startsWith(Teacher.WORD) && q.card !in study.cards && it in lessons.words }?.let { teacher.meet(study, it, day) } ?: study

    /** Words that can be read already and were never met. A few of them join every day. */
    private fun fresh(study: Study, day: Long): List<String> =
        if (study.words.values.count { it == day } >= A_DAY) emptyList()
        else lessons.lessons.filter { it.id in study.lessons }.asReversed().flatMap { it.words }.filter { Teacher.WORD + it !in study.cards && it !in study.words && teacher.canRead(study, it) && teacher.meaning(it).isNotEmpty() }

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

    /** The very first signs, for somebody who has not opened a lesson yet. */
    private fun beginning(random: Random): Pair<String, Lesson> = lessons.lessons.first().let { it.cards.random(random) to it }

    private fun hint(id: String, told: Set<String>) = if (id in told) null else "$id sounds like ${Kana.romaji(id)}"

    companion object {
        /** New words that fights add in one day. */
        const val A_DAY = 6
        private const val NEW = 15
        private const val FEW = 4
        private const val SIGNS = 30

        fun seconds(q: Question): Int = if (q.ask == Ask.TYPE) 5 + 2 * Kana.beats(q.kana).size else 10 + q.prompt.length / 4
    }
}

val Direction.english: String get() = when (this) { Direction.LEFT -> "From the left"; Direction.RIGHT -> "From the right"; Direction.ABOVE -> "From above" }
