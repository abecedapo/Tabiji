package io.github.abecedapo.tabiji.anki

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import org.json.JSONArray

data class AnkiDeck(val id: Long, val name: String, val learning: Int, val review: Int, val new: Int) {
    val due: Int get() = learning + review
}

enum class AnkiAccess { NOT_INSTALLED, NEEDS_PERMISSION, READY }

/** What phase 0 has to find out about the AnkiDroid version on this phone. */
data class AnkiReport(
    val decks: List<AnkiDeck>,
    /** Notes reviewed today, including reviews done inside AnkiDroid. Null: not offered. */
    val notesReviewedToday: Int?,
    /** Whether single cards report how often and when they were reviewed. */
    val cardHistoryOffered: Boolean,
)

/**
 * Reads AnkiDroid through its public content provider. Names and addresses come from
 * FlashCardsContract in the AnkiDroid repository. Nothing here changes a deck or a card.
 */
class AnkiDroid(private val context: Context) {

    fun access(): AnkiAccess {
        val installed = try {
            context.packageManager.getPackageInfo(PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        return when {
            !installed -> AnkiAccess.NOT_INSTALLED
            context.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED -> AnkiAccess.NEEDS_PERMISSION
            else -> AnkiAccess.READY
        }
    }

    /** Blocks while AnkiDroid opens its collection. Do not call on the main thread. */
    fun report(): AnkiReport = AnkiReport(
        decks = decks(),
        notesReviewedToday = count("notes", arrayOf("_id"), REVIEWED_TODAY),
        cardHistoryOffered = count("cards", arrayOf("reps", "last_review_time_secs"), REVIEWED_TODAY) != null,
    )

    private fun decks(): List<AnkiDeck> {
        val cursor = context.contentResolver.query(uri("decks"), null, null, null, null) ?: return emptyList()
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    // The three numbers are: in learning, to review, new.
                    val counts = JSONArray(it.text("deck_count"))
                    add(
                        AnkiDeck(
                            id = it.getLong(it.getColumnIndexOrThrow("deck_id")),
                            name = it.text("deck_name"),
                            learning = counts.optInt(0),
                            review = counts.optInt(1),
                            new = counts.optInt(2),
                        ),
                    )
                }
            }
        }
    }

    /** The number of rows, or null when this AnkiDroid version does not know the question. */
    private fun count(path: String, columns: Array<String>, search: String): Int? = try {
        context.contentResolver.query(uri(path), columns, search, null, null)?.use { cursor ->
            if (cursor.count > 0) {
                cursor.moveToFirst()
                columns.forEach { cursor.getColumnIndexOrThrow(it) }
            }
            cursor.count
        }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: UnsupportedOperationException) {
        null
    } catch (_: IllegalStateException) {
        null
    }

    private fun Cursor.text(column: String): String = getString(getColumnIndexOrThrow(column)).orEmpty()

    private fun uri(path: String): Uri = Uri.parse("content://$AUTHORITY/$path")

    companion object {
        const val PACKAGE = "com.ichi2.anki"
        const val AUTHORITY = "com.ichi2.anki.flashcards"
        const val PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
        private const val REVIEWED_TODAY = "rated:1"
    }
}
