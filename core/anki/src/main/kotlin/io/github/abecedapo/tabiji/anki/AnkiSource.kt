package io.github.abecedapo.tabiji.anki

data class AnkiDeck(val id: Long, val name: String, val learning: Int, val review: Int, val new: Int) {
    val due: Int get() = learning + review
}

enum class AnkiAccess { NOT_FOUND, NEEDS_PERMISSION, READY }

data class AnkiReport(
    val decks: List<AnkiDeck>,
    /** Reviews done today, including those done in Anki itself. Null: not offered. */
    val reviewedToday: Int?,
)

/** One card that is waiting. Its texts are plain: whatever stood around them in the deck is gone. */
data class AnkiCard(
    val note: Long, val ord: Int, val front: String, val back: String,
    /** When it would return, for each of the four answers. Empty if the app does not say. */
    val next: List<String> = emptyList(),
    val new: Boolean = false,
    /** Only known on a computer. */
    val id: Long = 0,
)

/** The four answers of Anki, in its own words. */
enum class AnkiGrade(val value: Int, val title: String) { AGAIN(1, "Again"), HARD(2, "Hard"), GOOD(3, "Good"), EASY(4, "Easy") }

/**
 * AnkiDroid on a phone, Anki with the AnkiConnect add-on on a computer. The app keeps its own schedule. This game only
 * asks what is due and hands back the answer. It never creates, changes or deletes a card or a deck.
 */
interface AnkiSource {
    val appName: String

    /** Shown when nothing was found. */
    val howToConnect: String

    /** Everything here may block. Do not call it on the main thread. */
    fun access(): AnkiAccess
    fun report(): AnkiReport

    /** Cards of this deck that are waiting now, in the order in which the app would show them. */
    fun cards(deck: AnkiDeck, limit: Int): List<AnkiCard>

    /** Hands an answer to the app. False if the app did not take it. */
    fun answer(card: AnkiCard, grade: AnkiGrade, millis: Long): Boolean

    /** Notes of this deck that were reviewed today, wherever that was. */
    fun reviewed(deck: AnkiDeck): Set<Long>
}

/** Cards are little web pages. Only their words are used, so nothing in a deck can run or load anything here. */
object AnkiText {
    fun plain(html: String): String = html
        .replace(Regex("(?is)<(style|script|template)\\b.*?</\\1\\s*>"), "").replace(Regex("(?s)<!--.*?-->"), "")
        .replace(Regex("\\[sound:[^]]*]|\\[anki:play:[^]]*]|\\[\\[type:[^]]*]]"), "")
        .replace(Regex("(?is)<rp\\b[^>]*>.*?</rp\\s*>"), "").replace(Regex("(?is)<rt\\b[^>]*>(.*?)</rt\\s*>"), "（$1）")
        .replace(Regex("(?i)<img\\b[^>]*>"), " (a picture) ")
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .replace(Regex("(?i)<(br|/?p|/?div|/?li|/?tr|/?h[1-6]|hr)\\b[^>]*>"), "\n").replace(Regex("(?s)<[^>]*>"), "")
        .let(::entities).lines().map { it.replace('\u00a0', ' ').replace(Regex(" {2,}"), " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n").take(LONGEST)

    /** An answer repeats its question first. Everything up to the line between them is left out. */
    fun back(html: String): String = Regex("(?is)<hr\\b[^>]*\\bid\\s*=\\s*[\"']?answer\\b[^>]*>").find(html)?.let { html.substring(it.range.last + 1) } ?: html

    private fun entities(text: String): String = Regex("&(#x?[0-9a-fA-F]+|\\w+);").replace(text) { m ->
        val name = m.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::sign)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::sign)
            else -> NAMES[name]
        } ?: m.value
    }

    private fun sign(code: Int): String? = code.takeIf { Character.isValidCodePoint(it) && it >= 32 }?.let { String(Character.toChars(it)) }

    private val NAMES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "hellip" to "…", "ndash" to "–", "mdash" to ", ", "rarr" to "→", "larr" to "←")
    private const val LONGEST = 600
}
