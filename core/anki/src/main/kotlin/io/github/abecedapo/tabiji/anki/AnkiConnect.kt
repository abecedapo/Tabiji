package io.github.abecedapo.tabiji.anki

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Reads Anki on a computer through the AnkiConnect add-on, which listens only on this machine. */
class AnkiConnect(private val address: String = "http://127.0.0.1:8765") : AnkiSource {
    override val appName = "Anki"
    override val howToConnect = "Open Anki on this computer. It needs the AnkiConnect add-on, number 2055492159."

    override fun access(): AnkiAccess = try {
        ask("version")
        AnkiAccess.READY
    } catch (_: IOException) {
        AnkiAccess.NOT_FOUND
    }

    override fun report(): AnkiReport {
        val names = ask("deckNames").jsonArray
        val stats = ask("getDeckStats", buildJsonObject { put("decks", names) }).jsonObject
        // The short name leaves out parent decks, so take the full names by ID.
        val full = ask("deckNamesAndIds").jsonObject.entries.associate { it.value.jsonPrimitive.long to it.key }
        val decks = stats.values.map { it.jsonObject }.map { deck ->
            val id = deck.getValue("deck_id").jsonPrimitive.long
            AnkiDeck(
                id = id,
                name = full[id] ?: deck.getValue("name").jsonPrimitive.content,
                learning = deck.getValue("learn_count").jsonPrimitive.int,
                review = deck.getValue("review_count").jsonPrimitive.int,
                new = deck.getValue("new_count").jsonPrimitive.int,
            )
        }.sortedBy { it.name }
        val today = try {
            ask("getNumCardsReviewedToday").jsonPrimitive.int
        } catch (_: IOException) {
            null
        }
        return AnkiReport(decks, today, cardHistoryOffered = true)
    }

    private fun ask(action: String, params: JsonObject = JsonObject(emptyMap())): JsonElement {
        val body = buildJsonObject {
            put("action", action)
            put("version", 6)
            put("params", params)
        }
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 1500
            connection.readTimeout = 8000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val answer = try {
                Json.parseToJsonElement(connection.inputStream.use { it.readBytes().decodeToString() }).jsonObject
            } catch (e: IllegalArgumentException) {
                throw IOException("This is not AnkiConnect", e)
            }
            val error = answer["error"]
            if (error != null && error !is JsonNull) throw IOException(error.jsonPrimitive.content)
            return answer["result"] ?: JsonArray(emptyList())
        } finally {
            connection.disconnect()
        }
    }
}
