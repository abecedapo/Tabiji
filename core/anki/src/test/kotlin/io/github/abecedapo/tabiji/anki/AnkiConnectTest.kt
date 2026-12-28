package io.github.abecedapo.tabiji.anki

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetSocketAddress

/** The answers follow the examples in the AnkiConnect documentation. */
class AnkiConnectTest {
    private fun <T> anki(answers: Map<String, String>, use: (AnkiConnect) -> T): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val action = Regex("\"action\":\"(\\w+)\"").find(exchange.requestBody.readBytes().decodeToString())!!.groupValues[1]
            val bytes = (answers[action] ?: """{"result": null, "error": "unsupported action"}""").toByteArray()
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
}
