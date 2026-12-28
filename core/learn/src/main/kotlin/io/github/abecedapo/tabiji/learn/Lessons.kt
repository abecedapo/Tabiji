package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One topic to remember: a sign, a group of joined signs, or a rule that is shown with [samples]. */
@Serializable
data class LearnCard(val id: String, val hint: String, val forms: List<String> = emptyList(), val samples: List<Sample> = emptyList()) {
    /** Everything that can be asked about it. */
    val all: List<String> get() = forms.ifEmpty { listOf(id) }
    val rule: Boolean get() = samples.isNotEmpty()
}

@Serializable
data class Sample(val kana: String, val wrong: List<String>)

@Serializable
data class LessonRow(val text: String, val cards: List<String>, /** Every sign gets its own page. */ val each: Boolean = true)

@Serializable
data class Lesson(val id: String, val title: String, val scene: String, val rows: List<LessonRow>, val words: List<String>) {
    val cards: List<String> get() = rows.flatMap { it.cards }
}

@Serializable
data class Chapter(val id: String, val title: String, val about: String, val lessons: List<Lesson>)

/** Two signs that people mix up, and how to tell them apart. */
@Serializable
data class LookAlike(val a: String, val b: String, val tell: String)

@Serializable
data class Vocable(val kana: String, val meaning: String) {
    val romaji: String get() = Kana.romaji(kana)
}

@Serializable
private data class Book(
    val partial: Int, val completed: Int, val mastered: Int,
    val chapters: List<Chapter>, val cards: List<LearnCard>, val pairs: List<LookAlike>, val words: List<Vocable>,
)

/** Everything that can be learned, read from resources/learn. */
class Lessons private constructor(book: Book, text: String) {
    val partial = book.partial
    val completed = book.completed
    val mastered = book.mastered
    val chapters: List<Chapter> = book.chapters
    val cards: Map<String, LearnCard> = book.cards.associateBy { it.id }
    val words: Map<String, Vocable> = book.words.associateBy { it.kana }
    val lessons: List<Lesson> = chapters.flatMap { it.lessons }
    private val pairs = book.pairs

    /** Which lesson teaches a sign. */
    private val home: Map<String, Lesson> = lessons.flatMap { l -> l.cards.map { it to l } }.toMap()

    /** Every single form, such as きゅ, with the card it belongs to. */
    val forms: Map<String, LearnCard> = book.cards.filter { !it.rule }.flatMap { c -> c.all.map { it to c } }.toMap()

    /** Changes with every change of the texts. Two devices can only solve a puzzle together if they have the same words. */
    val version: Int = text.fold(7) { h, c -> h * 31 + c.code } and 0xFFFFFF

    fun lesson(id: String): Lesson = lessons.first { it.id == id }
    fun chapter(id: String): Chapter = chapters.first { it.id == id }
    fun chapterOf(lesson: String): Chapter = chapters.first { c -> c.lessons.any { it.id == lesson } }
    fun card(id: String): LearnCard = cards.getValue(id)
    fun lessonOf(card: String): Lesson = home.getValue(card)
    fun lookAlike(a: String, b: String): LookAlike? = pairs.firstOrNull { (it.a == a && it.b == b) || (it.a == b && it.b == a) }
    fun lookAlikes(a: String): List<String> = pairs.mapNotNull { if (it.a == a) it.b else if (it.b == a) it.a else null }

    /** The lessons one needs to read this word, or null when it has signs that nobody teaches yet. */
    fun needs(word: String): Set<String>? {
        val katakana = word.any(Kana::isKatakana)
        val out = mutableSetOf<String>()
        var i = 0
        while (i < word.length) {
            val two = word.substring(i, minOf(i + 2, word.length))
            val card = when {
                two.length == 2 && two in forms -> forms.getValue(two).also { i++ }
                word[i] == 'っ' || word[i] == 'ッ' || word[i] == 'ー' -> cards[word[i].toString()]
                else -> forms[word[i].toString()]
            } ?: return null
            out += lessonOf(card.id).id
            i++
        }
        if (!katakana && LONG.any { it in word }) out += lessonOf("おう").id
        return out
    }

    companion object {
        private val LONG = listOf("おう", "こう", "そう", "とう", "のう", "ほう", "もう", "よう", "ろう", "ごう", "ぞう", "どう", "ぼう", "ぽう", "ょう", "ゅう", "うう", "くう", "すう", "つう", "ぬう", "ふう", "ゆう", "せい", "けい", "てい", "ねい", "えい", "れい", "かあ", "おお", "こお", "いい", "にい")

        fun load(): Lessons {
            val text = Lessons::class.java.getResourceAsStream("/learn/kana.json")?.use { it.readBytes().decodeToString() } ?: error("Missing file kana.json")
            return Lessons(Json.decodeFromString(Book.serializer(), text), text)
        }
    }
}
