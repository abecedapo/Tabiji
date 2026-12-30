package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal val wire = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun Card?.json(): JsonElement = if (this == null) JsonNull else wire.encodeToJsonElement(Card.serializer(), this)

/** One call of a database function over HTTPS. */
internal class Rpc(private val baseUrl: String, private val publishableKey: String) {
    inline fun <reified T> call(function: String, identity: Identity?, body: JsonObjectBuilder.() -> Unit): T {
        val text = request(function, identity, buildJsonObject(body))
        return try {
            wire.decodeFromString<T>(text)
        } catch (e: SerializationException) {
            throw IOException("Unexpected answer from $function", e)
        }
    }

    fun request(function: String, identity: Identity?, body: JsonObject): String {
        val full = buildJsonObject {
            identity?.let {
                put("p_player", it.playerId)
                put("p_secret", it.secret)
            }
            body.forEach { (key, value) -> put(key, value) }
        }
        val connection = URL("$baseUrl/rest/v1/rpc/$function").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("apikey", publishableKey)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(full.toString().toByteArray()) }
            val status = connection.responseCode
            if (status in 200..299) return connection.inputStream.use { it.readBytes().decodeToString() }
            val answer = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
            throw refusal(status, answer)
        } finally {
            connection.disconnect()
        }
    }

    private fun refusal(status: Int, answer: String): Exception {
        val message = runCatching { wire.parseToJsonElement(answer).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
        val reason = SessionException.Reason.entries.firstOrNull { it.name.equals(message, ignoreCase = true) }
        return when {
            reason != null -> SessionException(reason)
            status in 400..499 && status != 408 && status != 429 -> SessionException(SessionException.Reason.UNKNOWN)
            else -> IOException("Server answered $status")
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8000
    }
}
