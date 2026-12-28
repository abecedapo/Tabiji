package io.github.abecedapo.tabiji.anki

data class AnkiDeck(val id: Long, val name: String, val learning: Int, val review: Int, val new: Int) {
    val due: Int get() = learning + review
}

enum class AnkiAccess { NOT_FOUND, NEEDS_PERMISSION, READY }

/** What phase 0 has to find out about the Anki on this device. */
data class AnkiReport(
    val decks: List<AnkiDeck>,
    /** Reviews done today, including those done in Anki itself. Null: not offered. */
    val reviewedToday: Int?,
    /** Whether single cards report how often and when they were reviewed. */
    val cardHistoryOffered: Boolean,
)

/** AnkiDroid on a phone, Anki with the AnkiConnect add-on on a computer. Reading never changes a deck. */
interface AnkiSource {
    val appName: String

    /** Shown when nothing was found. */
    val howToConnect: String

    /** Both calls may block. Do not call them on the main thread. */
    fun access(): AnkiAccess
    fun report(): AnkiReport
}
