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
        when (uri.lastPathSegment) {
            "decks" -> MatrixCursor(arrayOf("deck_name", "deck_id", "deck_count", "options", "deck_dyn", "deck_desc")).apply {
                addRow(arrayOf<Any>("Kaishi 1.5k", 1700000000001L, "[2,31,15]", "{}", 0, ""))
                addRow(arrayOf<Any>("Core 2k::Kanji", 1700000000002L, "[0,0,20]", "{}", 0, ""))
            }
            "notes" -> {
                assertEquals("rated:1", search)
                MatrixCursor(columns).apply { repeat(42) { addRow(arrayOf(it.toLong())) } }
            }
            "cards" -> if (offersCards) MatrixCursor(columns).apply { addRow(arrayOf<Any>(7, 1798480000L)) }
            else throw IllegalArgumentException("uri $uri is not supported")
            else -> throw IllegalArgumentException("uri $uri is not supported")
        }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = error("the check must not write")
    override fun delete(uri: Uri, where: String?, args: Array<String>?): Int = error("the check must not write")
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?): Int = error("the check must not write")

    companion object {
        var offersCards = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnkiDroidTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val anki = AnkiDroid(app)

    @Before
    fun setUp() {
        FakeAnkiProvider.offersCards = true
        Robolectric.buildContentProvider(FakeAnkiProvider::class.java).create(AnkiDroid.AUTHORITY)
    }

    private fun install() = shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = AnkiDroid.PACKAGE })

    @Test
    fun `access goes from missing to permission to ready`() {
        assertEquals(AnkiAccess.NOT_INSTALLED, anki.access())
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
        assertEquals(42, report.notesReviewedToday)
        assertTrue(report.cardHistoryOffered)
    }

    @Test
    fun `an older AnkiDroid without card history still works`() {
        FakeAnkiProvider.offersCards = false
        val report = anki.report()
        assertFalse(report.cardHistoryOffered)
        assertEquals(2, report.decks.size)
    }

    @Test
    fun `an empty answer is not a crash`() {
        assertNull(app.contentResolver.query(Uri.parse("content://nobody.here/decks"), null, null, null, null))
    }
}
