package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.rules.Choice
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Calls the database functions in backend/supabase over plain HTTPS. */
class SupabaseTransport(
    private val baseUrl: String,
    private val publishableKey: String,
) : SessionTransport {

    private val json = Json { ignoreUnknownKeys = true }

    override fun register(name: String): Identity =
        call<RegisterDto>("guest_register") { put("p_name", name) }.let { Identity(it.playerId, it.secret) }

    override fun create(identity: Identity, rulesVersion: Int, size: Int): SessionInfo =
        call<InfoDto>("coop_create", identity) {
            put("p_rules_version", rulesVersion)
            put("p_size", size)
        }.toInfo()

    override fun join(identity: Identity, code: String, rulesVersion: Int): SessionInfo =
        call<InfoDto>("coop_join", identity) {
            put("p_code", code)
            put("p_rules_version", rulesVersion)
        }.toInfo()

    override fun poll(identity: Identity, sessionId: String, afterSeq: Int): Snapshot =
        call<SnapshotDto>("coop_poll", identity) {
            put("p_session", sessionId)
            put("p_after", afterSeq)
        }.toSnapshot()

    override fun act(identity: Identity, sessionId: String, round: Int, choice: Choice) {
        request("coop_act", identity) {
            put("p_session", sessionId)
            put("p_round", round)
            put("p_choice", choice.name)
        }
    }

    override fun check(identity: Identity, sessionId: String, round: Int, checksum: String) {
        request("coop_check", identity) {
            put("p_session", sessionId)
            put("p_round", round)
            put("p_checksum", checksum)
        }
    }

    override fun fillMissing(identity: Identity, sessionId: String, round: Int): Boolean =
        request("coop_fill", identity) {
            put("p_session", sessionId)
            put("p_round", round)
        }.trim() == "true"

    private inline fun <reified T> call(
        function: String,
        identity: Identity? = null,
        body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): T {
        val text = request(function, identity, buildJsonObject(body))
        return try {
            json.decodeFromString<T>(text)
        } catch (e: SerializationException) {
            throw IOException("Unexpected answer from $function", e)
        }
    }

    private inline fun request(
        function: String,
        identity: Identity?,
        body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): String = request(function, identity, buildJsonObject(body))

    private fun request(function: String, identity: Identity?, body: JsonObject): String {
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
        val message = runCatching { json.parseToJsonElement(answer).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
        val reason = SessionException.Reason.entries.firstOrNull { it.name.equals(message, ignoreCase = true) }
        return when {
            reason != null -> SessionException(reason)
            status in 400..499 && status != 408 && status != 429 -> SessionException(SessionException.Reason.UNKNOWN)
            else -> IOException("Server answered $status")
        }
    }

    @Serializable
    private data class RegisterDto(@SerialName("player_id") val playerId: String, val secret: String)

    @Serializable
    private data class InfoDto(
        @SerialName("session_id") val sessionId: String,
        val code: String,
        val seed: String,
        val size: Int,
        val seat: Int,
    ) {
        fun toInfo() = SessionInfo(sessionId, code, seed.toLong(), size, seat)
    }

    @Serializable
    private data class MemberDto(val seat: Int, val name: String, @SerialName("idle_seconds") val idleSeconds: Int)

    @Serializable
    private data class ActionDto(val seq: Int, val round: Int, val seat: Int, val choice: String, val automatic: Boolean)

    @Serializable
    private data class CheckDto(val round: Int, val seat: Int, val checksum: String)

    @Serializable
    private data class SnapshotDto(
        val playing: Boolean,
        val members: List<MemberDto>,
        val actions: List<ActionDto>,
        val checks: List<CheckDto>,
        @SerialName("open_round") val openRound: Int,
        @SerialName("open_round_seconds") val openRoundSeconds: Int,
    ) {
        fun toSnapshot() = Snapshot(
            playing = playing,
            members = members.map { Member(it.seat, it.name, it.idleSeconds) },
            actions = actions.map { ActionRow(it.seq, it.round, it.seat, Choice.valueOf(it.choice), it.automatic) },
            checks = checks.map { CheckRow(it.round, it.seat, it.checksum) },
            openRound = openRound,
            openRoundSeconds = openRoundSeconds,
        )
    }

    private companion object {
        const val TIMEOUT_MS = 8000
    }
}
