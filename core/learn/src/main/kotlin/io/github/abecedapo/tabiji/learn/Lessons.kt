package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * One topic to remember: a sign, a group of joined signs, a rule that is shown with [samples],
 * or something about sentences and kanji that comes with its own [tasks].
 */
@Serializable
data class LearnCard(
    val id: String, val hint: String, val forms: List<String> = emptyList(), val samples: List<Sample> = emptyList(),
    val tasks: List<Exercise> = emptyList(),
    /** What stands on the card and how it sounds, where the signs do not say it themselves. */
    @SerialName("face") private val shown: String? = null, @SerialName("sound") private val spoken: String? = null,
) {
    /** Everything that can be asked about it. */
    val all: List<String> get() = forms.ifEmpty { listOf(id) }
    val rule: Boolean get() = samples.isNotEmpty()
    val written: Boolean get() = tasks.isNotEmpty()
    val face: String get() = shown ?: if (rule) samples.first().kana else all.first()
    val sound: String get() = spoken ?: Kana.romaji(face)
}

/** A question that was written by hand. [kana] is how the Japanese in it is read, [tell] explains the answer. */
@Serializable
data class Exercise(
    val ask: Ask, val show: String, val right: String, val wrong: List<String>, val kana: String, val tell: String,
    val meaning: String? = null, /** The pieces of [right], when it is put together. */ val tiles: List<String> = emptyList(),
    /** Other orders of the same words that are just as right. */
    val also: List<String> = emptyList(),
)

@Serializable
data class Sample(val kana: String, val wrong: List<String>)

@Serializable
data class LessonRow(val text: String, val cards: List<String>, /** Every sign gets its own page. */ val each: Boolean = true, /** New words that come with this row. */ val words: List<String> = emptyList())

@Serializable
data class Lesson(val id: String, val title: String, val scene: String, val rows: List<LessonRow>, val words: List<String>) {
    val cards: List<String> get() = rows.flatMap { it.cards }
}

/** A script teaches how signs sound, sentences teach what words do together. */
@Serializable
enum class Teaches { SCRIPT, SENTENCES }

@Serializable
data class Chapter(val id: String, val title: String, val about: String, val lessons: List<Lesson>, val kind: Teaches = Teaches.SCRIPT)

/** Two signs that people mix up, and how to tell them apart. */
@Serializable
data class LookAlike(val a: String, val b: String, val tell: String)

@Serializable
data class Vocable(val kana: String, val meaning: String) {
    val romaji: String get() = Kana.romaji(kana)
}

@Serializable
private data class Book(
    val partial: Int = 70, val completed: Int = 85, val mastered: Int = 95,
    val chapters: List<Chapter>, val cards: List<LearnCard>, val pairs: List<LookAlike> = emptyList(), val words: List<Vocable>,
)

/** Everything that can be learned, read from resources/learn. */
class Lessons private constructor(book: Book, more: List<Book>, text: String, /** The pages of the book of the road, in order. */ val stories: List<Story>) {
    val partial = book.partial
    val completed = book.completed
    val mastered = book.mastered
    val chapters: List<Chapter> = book.chapters + more.flatMap { it.chapters }
    val cards: Map<String, LearnCard> = (book.cards + more.flatMap { it.cards }).associateBy { it.id }
    /** The first book that knows a word decides how it is explained. */
    val words: Map<String, Vocable> = (more.reversed().flatMap { it.words } + book.words).associateBy { it.kana }
    val lessons: List<Lesson> = chapters.flatMap { it.lessons }
    private val pairs = book.pairs + more.flatMap { it.pairs }

    /** Which lesson teaches a sign. */
    private val home: Map<String, Lesson> = lessons.flatMap { l -> l.cards.map { it to l } }.toMap()

    /** Every single form, such as きゅ, with the card it belongs to. */
    val forms: Map<String, LearnCard> = book.cards.filter { !it.rule && !it.written }.flatMap { c -> c.all.map { it to c } }.toMap()

    /** Changes with the texts about the two scripts, because reading puzzles are made of them. Two devices need the same words for that. */
    val version: Int = text.fold(7) { h, c -> h * 31 + c.code } and 0xFFFFFF

    /** The same for the sentences of one chapter, which stand on old stones and bells. */
    fun version(chapter: String): Int =
        if (chapter(chapter).kind == Teaches.SCRIPT) version
        else chapter(chapter).lessons.flatMap { inscriptions(it) }.fold(11) { h, e -> (h * 31 + e.hashCode()) } and 0xFFFFFF

    /** Sentences of a lesson with others beside them that say something else. */
    fun inscriptions(lesson: Lesson): List<Exercise> = lesson.cards.map(::card).flatMap { it.tasks }.filter { it.ask == Ask.WORD && ' ' in it.right && it.right.endsWith('。') }

    /** Which card a whole sentence belongs to. */
    fun cardOf(sentence: String): LearnCard? = cards.values.firstOrNull { c -> c.tasks.any { it.right == sentence } }

    fun story(id: String): Story = stories.first { it.id == id }
    fun lesson(id: String): Lesson = lessons.first { it.id == id }
    fun chapter(id: String): Chapter = chapters.first { it.id == id }
    fun chapterOf(lesson: String): Chapter = chapters.first { c -> c.lessons.any { it.id == lesson } }
    fun card(id: String): LearnCard = cards.getValue(id)
    fun lessonOf(card: String): Lesson = home.getValue(card)
    fun teaches(lesson: String): Teaches = chapterOf(lesson).kind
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
            fun text(name: String) = Lessons::class.java.getResourceAsStream("/learn/$name.json")?.use { it.readBytes().decodeToString() } ?: error("Missing file $name.json")
            fun book(text: String) = Json.decodeFromString(Book.serializer(), text)
            return Lessons(book(text("kana")), listOf(book(text("being")), book(text("grammar")), book(text("essential")), book(text("further")), book(text("special"))), text("kana"), Json.decodeFromString(ListSerializer(Story.serializer()), text("stories")))
        }
    }
}
