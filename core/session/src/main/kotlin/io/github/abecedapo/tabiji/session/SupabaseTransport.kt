package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.FriendVote
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Help
import io.github.abecedapo.tabiji.world.Letter
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Report
import io.github.abecedapo.tabiji.world.SharedStep
import io.github.abecedapo.tabiji.world.SharedTimer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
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
) : GameServer {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun Card?.json(): JsonElement = if (this == null) JsonNull else json.encodeToJsonElement(Card.serializer(), this)

    override fun register(name: String): Identity =
        call<RegisterDto>("guest_register") { put("p_name", name) }.let { Identity(it.playerId, it.secret) }

    override fun create(identity: Identity, rulesVersion: Int, size: Int, fighter: Card?): SessionInfo =
        call<InfoDto>("coop_create", identity) {
            put("p_rules_version", rulesVersion)
            put("p_size", size)
            put("p_fighter", fighter.json())
        }.toInfo()

    override fun join(identity: Identity, code: String, rulesVersion: Int, fighter: Card?): SessionInfo =
        call<InfoDto>("coop_join", identity) {
            put("p_code", code)
            put("p_rules_version", rulesVersion)
            put("p_fighter", fighter.json())
        }.toInfo()

    override fun poll(identity: Identity, sessionId: String, afterSeq: Int): Snapshot =
        call<SnapshotDto>("coop_poll", identity) {
            put("p_session", sessionId)
            put("p_after", afterSeq)
        }.toSnapshot()

    override fun act(identity: Identity, sessionId: String, round: Int, move: String) {
        request("coop_act", identity) {
            put("p_session", sessionId)
            put("p_round", round)
            put("p_choice", move)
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

    override fun inviteFriend(identity: Identity): String = call<CodeDto>("duo_invite", identity) {}.code

    override fun acceptFriend(identity: Identity, code: String) {
        request("duo_join", identity) { put("p_code", code) }
    }

    override fun leaveFriend(identity: Identity) {
        request("duo_leave", identity) {}
    }

    override fun sync(identity: Identity, report: Report): Post =
        call<PostDto>("duo_sync", identity) {
            put("p_card", report.card.json())
            put("p_steps", buildJsonArray { report.steps.forEach { add(it) } })
            put("p_votes", buildJsonObject { report.votes.forEach { (step, option) -> put(step, option) } })
            put("p_after", report.after)
        }.toPost()

    override fun sendGift(identity: Identity, parcel: Parcel) {
        request("gift_send", identity) {
            put("p_gift", parcel.id)
            put("p_item", parcel.item)
            put("p_count", parcel.count)
            put("p_note", parcel.note)
        }
    }

    override fun takeGift(identity: Identity, gift: String) {
        request("gift_take", identity) { put("p_gift", gift) }
    }

    override fun meet(identity: Identity, rulesVersion: Int, fighter: Card, foe: String): SessionInfo =
        call<InfoDto>("coop_meet", identity) {
            put("p_rules_version", rulesVersion)
            put("p_fighter", fighter.json())
            put("p_foe", foe)
        }.toInfo()

    override fun putSave(identity: Identity, base: Int, label: String, data: String): PutAnswer =
        call<PutDto>("save_put", identity) {
            put("p_base", base)
            put("p_label", label)
            put("p_data", data)
        }.let { PutAnswer(it.ok, it.revision, it.label) }

    override fun getSave(identity: Identity, have: Int): CloudSave? =
        call<SaveDto?>("save_get", identity) { put("p_have", have) }?.let { CloudSave(it.revision, it.label, it.data) }

    override fun putStudy(identity: Identity, base: Int, data: String): StudyAnswer =
        call<StudyPutDto>("study_put", identity) {
            put("p_base", base)
            put("p_data", data)
        }.let { StudyAnswer(it.ok, it.revision) }

    override fun getStudy(identity: Identity, have: Int): CloudStudy? =
        call<SaveDto?>("study_get", identity) { put("p_have", have) }?.let { CloudStudy(it.revision, it.data) }

    override fun askHelp(identity: Identity, id: String, card: String) {
        request("help_ask", identity) { put("p_help", id); put("p_card", card) }
    }

    override fun answerHelp(identity: Identity, id: String, text: String) {
        request("help_answer", identity) { put("p_help", id); put("p_text", text) }
    }

    override fun solveHelp(identity: Identity, id: String) {
        request("help_solve", identity) { put("p_help", id) }
    }

    override fun startTimer(identity: Identity, minutes: Int) {
        request("timer_start", identity) { put("p_minutes", minutes) }
    }

    override fun stopTimer(identity: Identity) {
        request("timer_stop", identity) {}
    }

    override fun inviteDevice(identity: Identity): String = call<CodeDto>("device_invite", identity) {}.code

    override fun claimDevice(code: String): Identity =
        call<RegisterDto>("device_claim") { put("p_code", code) }.let { Identity(it.playerId, it.secret) }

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
        val foe: String = "boar",
    ) {
        fun toInfo() = SessionInfo(sessionId, code, seed.toLong(), size, seat, foe)
    }

    @Serializable
    private data class CodeDto(val code: String)

    @Serializable
    private data class PutDto(val ok: Boolean, val revision: Int, val label: String)

    @Serializable
    private data class SaveDto(val revision: Int, val label: String = "", val data: String? = null)

    @Serializable
    private data class StudyPutDto(val ok: Boolean, val revision: Int)

    @Serializable
    private data class HelpDto(val id: String, val card: String, val mine: Boolean, val text: String? = null, val solved: Boolean = false)

    @Serializable
    private data class TimerDto(val minutes: Int, @SerialName("left_seconds") val leftSeconds: Int, val mine: Boolean)

    @Serializable
    private data class StepDto(val seq: Int, val step: String, val mine: Boolean)

    @Serializable
    private data class VoteDto(val step: String, val option: String)

    @Serializable
    private data class GiftDto(val id: String, val item: String, val count: Int, val note: String, val mine: Boolean, val taken: Boolean)

    @Serializable
    private data class DuoDto(
        val id: String,
        val name: String,
        val card: Card? = null,
        @SerialName("idle_seconds") val idleSeconds: Int,
        val steps: List<StepDto>,
        val votes: List<VoteDto>,
        @SerialName("calls_to") val callsTo: String? = null,
        val helps: List<HelpDto> = emptyList(),
        val timer: TimerDto? = null,
    )

    @Serializable
    private data class PostDto(val duo: DuoDto? = null, val gifts: List<GiftDto>) {
        fun toPost() = Post(
            letter = duo?.let { d ->
                Letter(
                    d.id, d.card?.copy(name = d.name) ?: Card(d.name), d.steps.map { SharedStep(it.seq, it.step, it.mine) },
                    d.votes.map { FriendVote(it.step, it.option) }, d.idleSeconds, d.callsTo,
                    d.helps.map { Help(it.id, it.card, it.mine, it.text, it.solved) }, d.timer?.let { SharedTimer(it.minutes, it.leftSeconds, it.mine) },
                )
            },
            gifts = gifts.map { Gift(it.id, it.item, it.count, it.note, it.mine, it.taken) },
        )
    }

    @Serializable
    private data class MemberDto(val seat: Int, val name: String, @SerialName("idle_seconds") val idleSeconds: Int, val fighter: Card? = null)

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
            members = members.map { Member(it.seat, it.name, it.idleSeconds, it.fighter) },
            actions = actions.map { ActionRow(it.seq, it.round, it.seat, it.choice, it.automatic) },
            checks = checks.map { CheckRow(it.round, it.seat, it.checksum) },
            openRound = openRound,
            openRoundSeconds = openRoundSeconds,
        )
    }

    private companion object {
        const val TIMEOUT_MS = 8000
    }
}
