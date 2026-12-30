package io.github.abecedapo.tabiji.anki

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import org.json.JSONArray

/**
 * Talks to AnkiDroid through its public content provider. Names and addresses come from
 * FlashCardsContract in the AnkiDroid repository. The only thing written is the answer to a card.
 */
class AnkiDroid(private val context: Context) : AnkiSource {
    override val appName = "AnkiDroid"
    override val howToConnect = "AnkiDroid is not installed on this phone."

    override fun access(): AnkiAccess {
        val installed = try {
            context.packageManager.getPackageInfo(PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        return when {
            !installed -> AnkiAccess.NOT_FOUND
            context.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED -> AnkiAccess.NEEDS_PERMISSION
            else -> AnkiAccess.READY
        }
    }

    /** Blocks while AnkiDroid opens its collection. */
    override fun report(): AnkiReport = AnkiReport(
        decks = decks(),
        reviewedToday = count("notes", arrayOf("_id"), REVIEWED_TODAY),
    )

    /** AnkiDroid says itself what comes next, and it keeps to the limits of the deck. */
    override fun cards(deck: AnkiDeck, limit: Int): List<AnkiCard> {
        val waiting = context.contentResolver.query(uri("schedule"), arrayOf("note_id", "ord", "next_review_times"), "limit=?, deckID=?", arrayOf("$limit", "${deck.id}"), null)?.use {
            buildList { while (it.moveToNext()) add(Triple(it.getLong(0), it.getInt(1), it.getString(2).orEmpty())) }
        }.orEmpty()
        return waiting.mapNotNull { (note, ord, times) ->
            context.contentResolver.query(uri("notes/$note/cards/$ord"), arrayOf("question_simple", "answer_pure"), null, null, null)?.use {
                if (!it.moveToFirst()) return@use null
                AnkiCard(note, ord, AnkiText.plain(it.getString(0).orEmpty()), AnkiText.plain(AnkiText.back(it.getString(1).orEmpty())), times(times), new = (count("notes", arrayOf("_id"), "nid:$note card:${ord + 1} is:new") ?: 0) > 0)
            }
        }
    }

    /** The times come with invisible marks around the numbers. */
    private fun times(json: String): List<String> = runCatching { JSONArray(json).let { a -> List(a.length()) { a.getString(it).filter { c -> c.category != CharCategory.FORMAT } } } }.getOrDefault(emptyList())

    override fun answer(card: AnkiCard, grade: AnkiGrade, millis: Long): Boolean = context.contentResolver.update(
        uri("schedule"),
        ContentValues().apply { put("note_id", card.note); put("ord", card.ord); put("answer_ease", grade.value); put("time_taken", millis.coerceIn(0, LONGEST)) },
        null, null,
    ) > 0

    override fun reviewed(deck: AnkiDeck): Set<Long> =
        context.contentResolver.query(uri("notes"), arrayOf("_id"), "${AnkiSearch.deck(deck.name)} $REVIEWED_TODAY", null, null)?.use { buildSet { while (it.moveToNext()) add(it.getLong(0)) } }.orEmpty()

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

        /** Anki itself counts at most a minute for one card. */
        private const val LONGEST = 60_000L
    }
}
