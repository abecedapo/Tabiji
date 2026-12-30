package io.github.abecedapo.tabiji.anki

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

/** The answers follow the examples in the AnkiConnect documentation. */
class AnkiConnectTest {
    private val asked = mutableListOf<String>()

    private fun <T> anki(answers: Map<String, String>, use: (AnkiConnect) -> T): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().decodeToString()
            asked += body
            val action = Regex("\"action\":\"(\\w+)\"").find(body)!!.groupValues[1]
            val query = Regex("\"query\":\"(.*?)\"\\}").find(body)?.groupValues?.get(1)
            val bytes = (answers["$action $query"] ?: answers[action] ?: """{"result": null, "error": "unsupported action"}""").toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return try { use(AnkiConnect("http://127.0.0.1:${server.address.port}")) } finally { server.stop(0) }
    }

    private val answers = mapOf(
        "version" to """{"result": 6, "error": null}""",
        "deckNames" to """{"result": ["Default", "Core 2k::Kanji"], "error": null}""",
        "deckNamesAndIds" to """{"result": {"Default": 1, "Core 2k::Kanji": 1651445861967}, "error": null}""",
        "getDeckStats" to """{"result": {"1651445861967": {"deck_id": 1651445861967, "name": "Kanji", "new_count": 20, "learn_count": 1, "review_count": 4, "total_in_deck": 1506}}, "error": null}""",
        "getNumCardsReviewedToday" to """{"result": 27, "error": null}""",
    )

    @Test
    fun `reads decks and today's reviews`() = anki(answers) {
        assertEquals(AnkiAccess.READY, it.access())
        val report = it.report()
        assertEquals(listOf(AnkiDeck(1651445861967, "Core 2k::Kanji", 1, 4, 20)), report.decks)
        assertEquals(27, report.reviewedToday)
    }

    @Test
    fun `an old add-on without today's number still works`() = anki(answers - "getNumCardsReviewedToday") {
        assertNull(it.report().reviewedToday)
    }

    @Test
    fun `no Anki is not a crash`() = assertEquals(AnkiAccess.NOT_FOUND, AnkiConnect("http://127.0.0.1:1").access())

    private fun card(id: Long, note: Long, type: Int, queue: Int, due: Long) =
        """{"answer": "<style>.card{color:red}</style>front $id<hr id=answer>back&nbsp;$id<br>[sound:x.mp3]", "question": "<div>front $id</div>", "deckName": "Core_2k", "modelName": "Basic", "fieldOrder": 0, "fields": {}, "css": "p {}", "cardId": $id, "interval": 16, "note": $note, "ord": 1, "type": $type, "queue": $queue, "due": $due, "reps": 1, "lapses": 0, "left": 6, "nextReviews": ["<\u206810\u2069m", "2d", "5d", "9d"]}"""

    @Test
    fun `cards come within the limits of the deck, learning first and new last`() {
        val deck = AnkiDeck(7, "Core_2k", 1, 2, 1)
        val q = "\\\"deck:Core\\\\_2k\\\""
        val more = answers + mapOf(
            "findCards $q is:due" to """{"result": [11, 12, 13, 14, 15], "error": null}""", "findCards $q is:new -is:suspended -is:buried" to """{"result": [21, 22], "error": null}""",
            // A card that waits for its minute (15) and a suspended one (14) are part of the search, too.
            "cardsInfo" to """{"result": [${card(11, 1, 2, 2, 900)}, ${card(12, 2, 2, 2, 800)}, ${card(13, 3, 1, 1, 1798480000)}, ${card(14, 4, 2, -1, 1)}, ${card(15, 5, 2, 2, 950)}, ${card(21, 6, 0, 0, 5)}, ${card(22, 7, 0, 0, 4)}, {}], "error": null}""",
        )
        anki(more) { a ->
            val cards = a.cards(deck, 10)
            assertEquals(listOf(13L, 12L, 11L, 22L), cards.map { it.id })
            assertEquals(listOf(false, false, false, true), cards.map { it.new })
            assertEquals(AnkiCard(3, 1, "front 13", "back 13", listOf("<10m", "2d", "5d", "9d"), false, 13), cards[0])
            assertEquals(2, a.cards(deck, 2).size)
        }
    }

    @Test
    fun `an answer goes back to Anki, and today's reviews are known by their notes`() {
        val more = answers + mapOf("answerCards" to """{"result": [true], "error": null}""", "findCards" to """{"result": [11, 12], "error": null}""", "cardsToNotes" to """{"result": [1], "error": null}""")
        anki(more) { a ->
            asked.clear()
            assertTrue(a.answer(AnkiCard(3, 1, "", "", id = 13), AnkiGrade.HARD, 4000))
            assertTrue(asked.single(), "\"answers\":[{\"cardId\":13,\"ease\":2}]" in asked.single())
            assertEquals(setOf(1L), a.reviewed(AnkiDeck(7, "Core", 0, 0, 0)))
            assertTrue(asked[1], "rated:1" in asked[1])
        }
        anki(answers + ("answerCards" to """{"result": [false], "error": null}""")) { assertFalse(it.answer(AnkiCard(3, 1, "", "", id = 99), AnkiGrade.GOOD, 1)) }
    }

    @Test
    fun `only the words of a card are used`() {
        fun plain(html: String) = AnkiText.plain(html)
        assertEquals("食（た）べる\nto eat", plain("<ruby>食<rp>(</rp><rt>た</rt><rp>)</rp></ruby>べる<br/>to eat"))
        assertEquals("a & b < c あ", plain("a &amp; b &lt; c &#12354;"))
        assertEquals("", plain("<script>alert(1)</script><style>\n.card {}\n</style>[sound:a.mp3][[type:Back]]"))
        assertEquals("(a picture)\nx", plain("<img src=\"http://example.com/track.png\"><div>x</div>"))
        assertEquals("back", plain(AnkiText.back("front\n\n<hr id=answer>\n\nback")))
        assertEquals("no line between them", plain(AnkiText.back("no line between them")))
        assertEquals("&nonsense; &#0;", plain("&nonsense; &#0;"))
        assertEquals("\"deck:My \\\"odd\\\" deck\\_1\\*\"", AnkiSearch.deck("My \"odd\" deck_1*"))
    }
}
