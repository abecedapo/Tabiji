package io.github.abecedapo.tabiji.anki

import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Talks to a real AnkiDroid on a real Android. tools/phone_test.sh installs it, opens it once and then starts this.
 * The cards are made here, because the game itself never makes any.
 */
@RunWith(AndroidJUnit4::class)
class RealAnkiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val resolver = instrumentation.targetContext.contentResolver
    private val anki = AnkiDroid(instrumentation.targetContext)
    private fun uri(path: String) = Uri.parse("content://${AnkiDroid.AUTHORITY}/$path")

    @Before
    fun allow() = instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, AnkiDroid.PERMISSION)

    private fun basic(): Long = resolver.query(uri("models"), arrayOf("_id", "name"), null, null, null)!!.use {
        val all = buildList { while (it.moveToNext()) add(it.getLong(0) to it.getString(1)) }
        println("note types: $all")
        (all.firstOrNull { (_, name) -> name == "Basic" } ?: all.first()).first
    }

    /** A deck of its own for each run, with this many new cards. */
    private fun deck(name: String, cards: Int): AnkiDeck {
        val id = ContentUris.parseId(resolver.insert(uri("decks"), ContentValues().apply { put("deck_name", name) })!!)
        val type = basic()
        repeat(cards) { n ->
            val note = resolver.insert(uri("notes"), ContentValues().apply { put("mid", type); put("flds", "<b>ことば</b> $n\u001fmeaning $n<br>[sound:none.mp3]") })!!
            resolver.update(Uri.withAppendedPath(note, "cards/0"), ContentValues().apply { put("deck_id", id) }, null, null)
        }
        return anki.report().decks.first { it.id == id }
    }

    @Test
    fun aWholeSession() {
        assertEquals(AnkiAccess.READY, anki.access())
        val name = "Tabiji_check \"${System.currentTimeMillis()}\""
        val deck = deck(name, 3)
        assertEquals(name, deck.name)
        assertEquals("three new ones", 3, deck.new)
        assertTrue(anki.reviewed(deck).isEmpty())

        val cards = anki.cards(deck, 10)
        println("cards: $cards")
        assertEquals(3, cards.size)
        assertTrue("all of them are new", cards.all { it.new })
        assertEquals("ことば 0", cards[0].front)
        assertEquals("meaning 0", cards[0].back)
        assertEquals("four answers, four times", 4, cards[0].next.size)
        assertTrue("${cards[0].next}", cards[0].next.all { t -> t.isNotBlank() && t.none { it.category == CharCategory.FORMAT } })
        assertEquals(1, anki.cards(deck, 1).size)

        assertTrue(anki.answer(cards[0], AnkiGrade.EASY, 4_000))
        assertEquals("known by its note", setOf(cards[0].note), anki.reviewed(deck))
        val rest = anki.cards(deck, 10)
        assertFalse("an easy card is gone for today", rest.any { it.note == cards[0].note })
        assertEquals(2, rest.size)
        assertTrue(anki.answer(rest[0], AnkiGrade.AGAIN, 2_000))
        val now = anki.report().decks.first { it.id == deck.id }
        println("after two answers: $now, today ${anki.report().reviewedToday}")
        assertEquals("one is still new", 1, now.new)
        assertTrue("one is being learned", now.due >= 1)
        assertEquals(2, anki.reviewed(deck).size)
        assertTrue(anki.report().reviewedToday!! >= 2)
    }

    /** Leaves a deck behind that the test through the screens uses. */
    @Test
    fun zLeavesADeck() {
        if (anki.report().decks.none { it.name == "Screens" }) deck("Screens", 2)
        assertEquals(2, anki.report().decks.first { it.name == "Screens" }.new)
    }
}
