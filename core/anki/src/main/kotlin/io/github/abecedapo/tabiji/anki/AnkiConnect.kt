package io.github.abecedapo.tabiji.anki

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Talks to Anki on a computer through the AnkiConnect add-on, which listens only on this machine. */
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
        return AnkiReport(decks, today)
    }

    /**
     * The add-on has no list of what Anki would show next. So the due cards come from a search, and the numbers of the
     * deck say how many of them the limits of the player let through.
     */
    override fun cards(deck: AnkiDeck, limit: Int): List<AnkiCard> {
        val due = if (deck.due > 0) find("${named(deck)} is:due").take(BATCH) else emptyList()
        val new = if (deck.new > 0) find("${named(deck)} is:new -is:suspended -is:buried").take(limit) else emptyList()
        if (due.isEmpty() && new.isEmpty()) return emptyList()
        val all = ask("cardsInfo", buildJsonObject { put("cards", JsonArray((due + new).map { JsonPrimitive(it) })) }).jsonArray.map { it.jsonObject }.filter { "cardId" in it }
        val (fresh, old) = all.partition { it.number("type") == 0L && it.number("queue") == 0L }
        // What is being learned comes first, then the reviews, by the day they were due.
        val waiting = old.filter { (it.number("queue") ?: 0L) > 0 }.sortedWith(compareBy({ if (it.number("queue") == 2L) 1 else 0 }, { it.number("due") ?: 0L })).take(deck.due)
        return (waiting + fresh.sortedBy { it.number("due") ?: 0L }.take(deck.new)).take(limit).map { c ->
            AnkiCard(
                note = c.number("note") ?: 0L, ord = (c.number("ord") ?: 0L).toInt(),
                front = AnkiText.plain(c.getValue("question").jsonPrimitive.content), back = AnkiText.plain(AnkiText.back(c.getValue("answer").jsonPrimitive.content)),
                next = (c["nextReviews"] as? JsonArray)?.map { it.jsonPrimitive.content.replace(Regex("[\u2068\u2069]"), "") }.orEmpty(),
                new = c in fresh, id = c.getValue("cardId").jsonPrimitive.long,
            )
        }
    }

    override fun answer(card: AnkiCard, grade: AnkiGrade, millis: Long): Boolean =
        ask("answerCards", buildJsonObject { putJsonArray("answers") { addJsonObject { put("cardId", card.id); put("ease", grade.value) } } }).jsonArray.firstOrNull()?.jsonPrimitive?.booleanOrNull == true

    override fun reviewed(deck: AnkiDeck): Set<Long> {
        val cards = find("${named(deck)} rated:1")
        if (cards.isEmpty()) return emptySet()
        return ask("cardsToNotes", buildJsonObject { put("cards", JsonArray(cards.map { JsonPrimitive(it) })) }).jsonArray.map { it.jsonPrimitive.long }.toSet()
    }

    private fun find(query: String): List<Long> = ask("findCards", buildJsonObject { put("query", query) }).jsonArray.map { it.jsonPrimitive.long }

    private fun JsonObject.number(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

    private fun named(deck: AnkiDeck) = AnkiSearch.deck(deck.name)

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

    private companion object {
        const val BATCH = 200
    }
}

/** Anki's own search. A name may hold signs that mean something there. */
object AnkiSearch {
    fun deck(name: String): String = "\"deck:" + name.replace("\\", "\\\\").replace("\"", "\\\"").replace("*", "\\*").replace("_", "\\_") + "\""
}
