package io.github.abecedapo.tabiji.anki

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Answers like AnkiDroid's provider does, as described in FlashCardsContract. */
class FakeAnkiProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, columns: Array<String>?, search: String?, args: Array<String>?, order: String?): Cursor? =
        when (uri.pathSegments.let { if (it.size == 4) "card" else it.last() }) {
            "decks" -> MatrixCursor(arrayOf("deck_name", "deck_id", "deck_count", "options", "deck_dyn", "deck_desc")).apply {
                addRow(arrayOf<Any>("Kaishi 1.5k", 1700000000001L, "[2,31,15]", "{}", 0, ""))
                addRow(arrayOf<Any>("Core 2k::Kanji", 1700000000002L, "[0,0,20]", "{}", 0, ""))
            }
            "notes" -> when {
                search == "rated:1" -> MatrixCursor(columns).apply { repeat(42) { addRow(arrayOf(it.toLong())) } }
                search == "\"deck:Kaishi 1.5k\" rated:1" -> MatrixCursor(columns).apply { addRow(arrayOf(71L)); addRow(arrayOf(72L)) }
                search == "nid:502 card:2 is:new" -> MatrixCursor(columns).apply { addRow(arrayOf(502L)) }
                // This is what the provider does when nothing was found.
                search!!.startsWith("nid:") -> null
                else -> error("unknown search $search")
            }
            "schedule" -> {
                assertEquals("limit=?, deckID=?", search)
                assertEquals("1700000000001", args!![1])
                MatrixCursor(columns).apply {
                    listOf<Array<Any>>(arrayOf(501L, 0, "[\"<\\u206810\\u2069m\",\"2d\",\"5d\",\"9d\"]"), arrayOf(502L, 1, "[]")).take(args[0].toInt()).forEach { addRow(it) }
                }
            }
            "card" -> MatrixCursor(columns).apply { addRow(arrayOf<Any>("<b>front</b> ${uri.pathSegments[1]}", "back ${uri.pathSegments[3]}<br>[sound:a.mp3]")) }
            else -> throw IllegalArgumentException("uri $uri is not supported")
        }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = error("the check must not write")
    override fun delete(uri: Uri, where: String?, args: Array<String>?): Int = error("the check must not write")
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?): Int {
        assertEquals("only answers are ever written", "schedule", uri.lastPathSegment)
        assertEquals(setOf("note_id", "ord", "answer_ease", "time_taken"), values!!.keySet())
        written += ContentValues(values)
        return if (values.getAsLong("note_id") == 501L) 1 else 0
    }

    companion object {
        val written = mutableListOf<ContentValues>()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnkiDroidTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val anki = AnkiDroid(app)

    @Before
    fun setUp() {
        FakeAnkiProvider.written.clear()
        Robolectric.buildContentProvider(FakeAnkiProvider::class.java).create(AnkiDroid.AUTHORITY)
    }

    private fun install() = shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = AnkiDroid.PACKAGE })

    @Test
    fun `access goes from missing to permission to ready`() {
        assertEquals(AnkiAccess.NOT_FOUND, anki.access())
        install()
        assertEquals(AnkiAccess.NEEDS_PERMISSION, anki.access())
        shadowOf(app).grantPermissions(AnkiDroid.PERMISSION)
        assertEquals(AnkiAccess.READY, anki.access())
    }

    @Test
    fun `reads decks and today's reviews`() {
        val report = anki.report()
        assertEquals(listOf("Kaishi 1.5k", "Core 2k::Kanji"), report.decks.map { it.name })
        assertEquals(33, report.decks[0].due)
        assertEquals(15, report.decks[0].new)
        assertEquals(42, report.reviewedToday)
    }

    @Test
    fun `cards that are due come with their words`() {
        val deck = anki.report().decks[0]
        assertEquals(
            listOf(AnkiCard(501, 0, "front 501", "back 0", listOf("<10m", "2d", "5d", "9d"), new = false), AnkiCard(502, 1, "front 502", "back 1", emptyList(), new = true)),
            anki.cards(deck, 10),
        )
        assertEquals(1, anki.cards(deck, 1).size)
        assertTrue("asking writes nothing", FakeAnkiProvider.written.isEmpty())
        assertEquals(setOf(71L, 72L), anki.reviewed(deck))
    }

    @Test
    fun `an answer goes back to AnkiDroid`() {
        assertTrue(anki.answer(AnkiCard(501, 0, "", ""), AnkiGrade.GOOD, 5_000))
        assertFalse("a card that is gone", anki.answer(AnkiCard(9, 0, "", ""), AnkiGrade.AGAIN, 900_000))
        val (first, second) = FakeAnkiProvider.written
        assertEquals("501 0 3 5000", listOf("note_id", "ord", "answer_ease", "time_taken").joinToString(" ") { "${first.get(it)}" })
        assertEquals("a minute at most, like in Anki", 60_000L, second.getAsLong("time_taken"))
    }

    @Test
    fun `an empty answer is not a crash`() {
        assertNull(app.contentResolver.query(Uri.parse("content://nobody.here/decks"), null, null, null, null))
    }
}
