package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class Standing { NEW, PARTIAL, COMPLETED, MASTERED }

/** The best result of a chapter. After a partial pass only the [open] lessons are asked again. */
@Serializable
data class ExamRecord(val standing: Standing = Standing.NEW, val score: Int = 0, val open: Set<String> = emptySet(), val tries: Int = 0)

/** One answer, kept to find out what gets mixed up. */
@Serializable
data class Trial(val card: String, val taken: String? = null)

@Serializable
data class Note(val text: String, val by: String? = null, val at: Long = 0)

/**
 * Everything a player has learned. It belongs to the player, not to a character, and is stored apart
 * from the save. Two devices never have to choose: [merge] joins what both of them did.
 */
@Serializable
data class Study(
    val version: Int = VERSION,
    val cards: Map<String, Memory> = emptyMap(),
    /** Finished lessons, and lessons of passed exams. */
    val lessons: Set<String> = emptySet(),
    val exams: Map<String, ExamRecord> = emptyMap(),
    /** Answers on each day. */
    val days: Map<Long, Int> = emptyMap(),
    val trials: List<Trial> = emptyList(),
    /** Own words for a sign, or those of the friend. */
    val notes: Map<String, Note> = emptyMap(),
    /** Words met in the world, with the day of the first meeting. */
    val words: Map<String, Long> = emptyMap(),
    /** A lesson, review or exam that was interrupted. */
    val running: Quiz? = null,
    /** Type the answers instead of choosing them. */
    val typing: Boolean = false,
    /** Whether the friend may see lessons, strong signs and study days. */
    val shares: Boolean = true,
    /** When one of the two settings above changed. The newest one wins between devices. */
    val settled: Long = 0,
    /** Explanations of the friend that have arrived, by the number of the question. */
    val heard: Set<String> = emptySet(),
    /** Pages of the book of the road that were read. This and everything below is new in version 2. */
    val pages: Map<String, Reading> = emptyMap(),
    /** What can be understood by ear. It has a schedule of its own, because eyes and ears forget at different speeds. */
    val ears: Map<String, Memory> = emptyMap(),
    /** The three tasks of the day, and how many were done on each of the last days. */
    val plan: Plan? = null,
    val trained: Map<Long, Int> = emptyMap(),
    /** Topics whose right answer has made the hero stronger today. Each counts once a day. */
    val counted: Tally = Tally(),
    /** Decks from another app, and the cards of them that counted today. */
    val decks: Decks = Decks(),
    val carded: Tally = Tally(),
    /** New cards from those decks that were shown today. */
    val fresh: Tally = Tally(),
) {
    companion object {
        const val VERSION = 2
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun write(study: Study): String = json.encodeToString(serializer(), study)

        /** Null when the text is damaged or comes from a newer game. */
        fun read(text: String): Study? = runCatching {
            if (json.parseToJsonElement(text).jsonObject.getValue("version").jsonPrimitive.int > VERSION) null
            else json.decodeFromString(serializer(), text)
        }.getOrNull()

        /** Joins the work of two devices. The order does not matter, and joining twice changes nothing. */
        fun merge(a: Study, b: Study): Study = Study(
            cards = (a.cards.keys + b.cards.keys).associateWith { k -> newer(a.cards[k], b.cards[k]) },
            lessons = a.lessons + b.lessons,
            exams = (a.exams.keys + b.exams.keys).associateWith { k -> better(a.exams[k] ?: ExamRecord(), b.exams[k] ?: ExamRecord()) },
            days = (a.days.keys + b.days.keys).associateWith { maxOf(a.days[it] ?: 0, b.days[it] ?: 0) },
            trials = if (b.trials.size > a.trials.size) b.trials else a.trials,
            notes = (a.notes.keys + b.notes.keys).associateWith { k -> listOfNotNull(a.notes[k], b.notes[k]).maxWith(compareBy({ it.at }, { it.text })) },
            words = (a.words.keys + b.words.keys).associateWith { minOf(a.words[it] ?: Long.MAX_VALUE, b.words[it] ?: Long.MAX_VALUE) },
            running = a.running,
            typing = if (b.settled > a.settled) b.typing else a.typing,
            shares = if (b.settled > a.settled) b.shares else a.shares,
            settled = maxOf(a.settled, b.settled), heard = a.heard + b.heard,
            pages = (a.pages.keys + b.pages.keys).associateWith { k -> listOfNotNull(a.pages[k], b.pages[k]).let { r -> Reading(r.maxOf { it.best }, r.maxOf { it.times }, r.maxOf { it.last }) } },
            ears = (a.ears.keys + b.ears.keys).associateWith { k -> newer(a.ears[k], b.ears[k]) },
            plan = plan(a.plan, b.plan),
            trained = (a.trained.keys + b.trained.keys).associateWith { maxOf(a.trained[it] ?: 0, b.trained[it] ?: 0) },
            counted = a.counted + b.counted, carded = a.carded + b.carded, fresh = a.fresh + b.fresh,
            decks = listOf(a.decks, b.decks).maxWith(compareBy({ it.at }, { it.toString() })),
        )

        /** The same day has one plan. If two devices made different ones, both keep the same of the two. */
        private fun plan(a: Plan?, b: Plan?): Plan? {
            if (a == null || b == null || a.day != b.day) return listOfNotNull(a, b).maxByOrNull { it.day }
            return if (a.tasks == b.tasks) a.copy(done = a.done + b.done) else maxOf(a, b, compareBy({ it.done.size }, { it.tasks.size }, { it.toString() }))
        }

        private fun newer(a: Memory?, b: Memory?): Memory =
            listOfNotNull(a, b).maxWith(compareBy({ it.right + it.wrong }, { it.last }, { it.stability }))

        private fun better(a: ExamRecord, b: ExamRecord): ExamRecord {
            val best = maxOf(a, b, compareBy({ it.standing }, { it.score }, { -it.open.size }))
            return best.copy(tries = maxOf(a.tries, b.tries))
        }
    }
}

/** Things that happened on one day. A new day starts empty, so the list never grows for long. */
@Serializable
data class Tally(val day: Long = 0, val done: Set<String> = emptySet()) {
    fun on(day: Long): Set<String> = if (day == this.day) done else emptySet()
    fun with(day: Long, more: Collection<String>) = Tally(day, on(day) + more)
    operator fun plus(other: Tally): Tally = when { day == other.day -> Tally(day, done + other.done); day > other.day -> this; else -> other }
}

/** A deck that the player chose, and what it teaches. */
@Serializable
data class DeckChoice(val id: Long, val name: String, val branch: Branch, val active: Boolean = true)

/** [fresh] is how many new cards this game shows in a day. The app that owns the deck has a limit of its own. */
@Serializable
data class Decks(val chosen: List<DeckChoice> = emptyList(), val fresh: Int = 15, /** Reviews done in the other app count as well. */ val outside: Boolean = true, val at: Long = 0)

// ---- A run of questions

enum class QuizKind { LESSON, REVIEW, EXAM, DRILL, /** Twelve questions of one day. Like an exam, it explains nothing before its end. */ CONTEST, /** A page to read, with questions about it. */ STORY, LISTENING;

    val silent: Boolean get() = this == EXAM || this == CONTEST
}

enum class Ask {
    /** Shows a sign or word and asks how it sounds. */
    SOUND,

    /** Shows a sound and asks for the sign or word. */
    SIGN,

    /** Shows a sign or word, the answer is typed. */
    TYPE,

    /** Shows a sound, the word is put together from single signs. */
    BUILD,

    /** Shows a word and asks what it means. */
    MEANING,

    /** Shows a meaning and asks for the word. */
    WORD,

    /** Shows a sentence without its ending and asks for it. */
    GAP,

    /** Says something aloud and asks what it means. Nothing is written down until the answer is given. */
    HEAR,

    /** Asks in English about a page that was read. */
    TOLD,
}

@Serializable
data class Question(
    val card: String,
    val ask: Ask,
    /** What is shown. */
    val prompt: String,
    /** The kana that is meant, for checking and explaining. */
    val kana: String,
    val right: String,
    val options: List<String> = emptyList(),
    val meaning: String? = null,
    /** Asked again after a mistake. It no longer changes the schedule. */
    val again: Boolean = false,
    /** The explanation, where it was written together with the question. */
    val tell: String? = null,
    val also: List<String> = emptyList(),
) {
    /** Spaces only help the eye, and tiles are put together without them. */
    fun accepts(given: String): Boolean = if (ask == Ask.TYPE) Kana.accepts(kana, given) else (also + right).any { it.filter { c -> c != ' ' } == given.filter { c -> c != ' ' } }
}

@Serializable
sealed interface Page {
    /** Somebody explains, and shows some signs. */
    @Serializable
    data class Say(val text: String, val signs: List<String> = emptyList()) : Page

    /** One new sign, large. */
    @Serializable
    data class Show(val card: String) : Page

    /** A page of the book, by its number. */
    @Serializable
    data class Read(val story: String) : Page

    @Serializable
    data class Asked(val question: Question) : Page
}

/** What is said after an answer. */
@Serializable
data class Verdict(val good: Boolean, val given: String, val right: String, val tell: String?)

@Serializable
data class Quiz(
    val kind: QuizKind,
    /** The lesson or chapter, or the name of a drill. */
    val id: String,
    val title: String,
    val pages: List<Page>,
    val questions: Int,
    val verdict: Verdict? = null,
    val good: Int = 0,
    val bad: Int = 0,
    /** Cards with a mistake, and how many. */
    val missed: Map<String, Int> = emptyMap(),
    /** Lesson to asked and right, for the exam. */
    val topics: Map<String, List<Int>> = emptyMap(),
    /** Wrong answers of an exam, explained at the end. */
    val mistakes: List<Verdict> = emptyList(),
    /** Every answer of a contest, in order. */
    val marks: List<Boolean> = emptyList(),
) {
    val page: Page? get() = pages.firstOrNull()
    val left: Int get() = pages.count { it is Page.Asked }
}

/** How a run ended. [reached] are the milestones that other parts of the game wait for. */
data class Ended(
    val kind: QuizKind, val id: String, val title: String, val score: Int, val good: Int, val bad: Int,
    val standing: Standing? = null, val open: Set<String> = emptySet(), val mistakes: List<Verdict> = emptyList(), val missed: List<String> = emptyList(), val reached: List<String> = emptyList(),
    val marks: List<Boolean> = emptyList(),
)
