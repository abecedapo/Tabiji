package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Deal
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Sheet
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The functions of the migration more_friends. */
internal class SupabaseCircle(private val rpc: Rpc) : CircleServer {
    private fun send(function: String, identity: Identity, body: JsonObjectBuilder.() -> Unit): String = rpc.request(function, identity, buildJsonObject(body))
    private val Audience.wire: String get() = name.lowercase()

    override fun circle(identity: Identity, sheet: Sheet): Circle =
        rpc.call<CircleDto>("circle_sync", identity) { put("p_sheet", wire.encodeToJsonElement(Sheet.serializer(), sheet)) }.toCircle()

    override fun setHandle(identity: Identity, handle: String) { send("handle_set", identity) { put("p_handle", handle) } }

    override fun setProfile(identity: Identity, about: String, byName: Audience, profile: Audience, presence: Audience) {
        send("profile_set", identity) { put("p_about", about); put("p_name", byName.wire); put("p_profile", profile.wire); put("p_presence", presence.wire) }
    }

    override fun find(identity: Identity, text: String): List<Person> =
        rpc.call<List<PersonDto>>("people_find", identity) { put("p_text", text) }.map { it.toPerson() }

    override fun askFriendship(identity: Identity, person: String, note: String) { send("friend_ask", identity) { put("p_to", person); put("p_note", note) } }
    override fun answerFriendship(identity: Identity, person: String, yes: Boolean) { send("friend_reply", identity) { put("p_from", person); put("p_yes", yes) } }
    override fun endFriendship(identity: Identity, person: String) { send("friend_end", identity) { put("p_other", person) } }
    override fun block(identity: Identity, person: String, on: Boolean) { send("person_block", identity) { put("p_other", person); put("p_on", on) } }

    override fun report(identity: Identity, id: String, person: String, reason: Complaint, message: String?) {
        send("person_report", identity) { put("p_report", id); put("p_other", person); put("p_reason", reason.name.lowercase()); put("p_message", message?.let(::JsonPrimitive) ?: JsonNull) }
    }

    override fun say(identity: Identity, id: String, person: String, text: String) { send("message_send", identity) { put("p_message", id); put("p_to", person); put("p_text", text) } }

    override fun messages(identity: Identity, person: String, after: Long): List<Message> =
        rpc.call<List<MessageDto>>("messages_get", identity) { put("p_with", person); put("p_after", after) }.map { Message(it.seq, it.id, it.mine, it.text, it.ago) }

    override fun giveTo(identity: Identity, parcel: Parcel) {
        send("gift_give", identity) { put("p_gift", parcel.id); put("p_to", parcel.to); put("p_item", parcel.item); put("p_count", parcel.count); put("p_note", parcel.note) }
    }

    override fun offerTrade(identity: Identity, deal: Deal) {
        send("trade_offer", identity) { put("p_trade", deal.id); put("p_to", deal.with); put("p_item", deal.item); put("p_count", deal.count); put("p_wants", deal.wants); put("p_wanted", deal.wanted) }
    }

    override fun endTrade(identity: Identity, trade: String, state: TradeState): TradeState =
        rpc.call<StateDto>("trade_end", identity) { put("p_trade", trade); put("p_state", state.name.lowercase()) }.state.let(::stateOf)

    override fun enterContest(identity: Identity, day: Long, kind: String, points: Int) {
        send("contest_enter", identity) { put("p_day", day); put("p_kind", kind); put("p_points", points) }
    }

    override fun openParty(identity: Identity, rulesVersion: Int, fighter: Card, foe: String, size: Int, friends: List<String>): SessionInfo =
        rpc.call<SupabaseTransport.InfoDto>("party_open", identity) {
            put("p_rules_version", rulesVersion); put("p_fighter", fighter.json()); put("p_foe", foe); put("p_size", size); put("p_friends", buildJsonArray { friends.forEach { add(it) } })
        }.toInfo()

    override fun joinParty(identity: Identity, session: String, rulesVersion: Int, fighter: Card): SessionInfo =
        rpc.call<SupabaseTransport.InfoDto>("party_join", identity) { put("p_session", session); put("p_rules_version", rulesVersion); put("p_fighter", fighter.json()) }.toInfo()

    override fun leaveParty(identity: Identity, session: String) { send("party_leave", identity) { put("p_session", session) } }

    override fun startParty(identity: Identity, session: String): SessionInfo =
        rpc.call<SupabaseTransport.InfoDto>("party_start", identity) { put("p_session", session) }.toInfo()

    override fun makeRecovery(identity: Identity): String = rpc.call<SupabaseTransport.CodeDto>("recovery_make", identity) {}.code

    override fun recover(code: String): Identity =
        rpc.call<SupabaseTransport.RegisterDto>("recovery_use", null) { put("p_code", code) }.let { Identity(it.playerId, it.secret) }

    override fun deleteAccount(identity: Identity) { send("account_delete", identity) {} }

    @Serializable
    private data class StateDto(val state: String)

    @Serializable
    private data class MessageDto(val seq: Long, val id: String, val mine: Boolean, val text: String, @SerialName("ago_seconds") val ago: Int)

    @Serializable
    private data class PersonDto(
        val id: String, val name: String, val handle: String? = null, val tag: String? = null, val about: String = "", val card: Card? = null, val sheet: Sheet? = null,
        @SerialName("idle_seconds") val idle: Int? = null, val relation: String = "friend", val companion: Boolean = false, val unread: Int = 0, val note: String = "", val mine: Boolean? = null,
    ) {
        fun toPerson() = Person(
            // The name on the card is what the game said last, the name in front is what the server knows.
            id, name, handle, tag, about, card?.copy(name = name), sheet, idle,
            mine?.let { if (it) Relation.ASKED else Relation.ASKS } ?: Relation.entries.firstOrNull { it.name.equals(relation, ignoreCase = true) } ?: Relation.NONE, companion, unread, note,
        )
    }

    @Serializable
    private data class MeDto(
        val id: String, val tag: String, val handle: String? = null, val about: String = "", @SerialName("sees_name") val seesName: String,
        @SerialName("sees_profile") val seesProfile: String, @SerialName("sees_presence") val seesPresence: String, val recovery: Boolean = false,
    )

    @Serializable
    private data class BlockedDto(val id: String, val name: String, val handle: String? = null)

    @Serializable
    private data class CallDto(@SerialName("session_id") val session: String, val host: String, val name: String, val foe: String, val size: Int, val version: Int, val members: Int)

    @Serializable
    private data class ScoreDto(val player: String, val day: Long, val kind: String, val points: Int)

    @Serializable
    private data class TradeDto(val id: String, val with: String, val name: String, val mine: Boolean, val item: String, val count: Int, val wants: String, val wanted: Int, val state: String)

    @Serializable
    private data class CircleDto(
        val me: MeDto, val friends: List<PersonDto>, val asks: List<PersonDto>, val blocked: List<BlockedDto>, val calls: List<CallDto>, val entries: List<ScoreDto>, val trades: List<TradeDto>,
        val givers: Map<String, String> = emptyMap(),
    ) {
        fun toCircle() = Circle(
            Me(me.id, me.tag, me.handle, me.about, audience(me.seesName), audience(me.seesProfile), audience(me.seesPresence), me.recovery),
            friends.map { it.toPerson() }, asks.map { it.toPerson() }, blocked.map { Blocked(it.id, it.name, it.handle) },
            calls.map { Call(it.session, it.host, it.name, it.foe, it.size, it.members, it.version) }, entries.map { Score(it.player, it.day, it.kind, it.points) },
            trades.map { Trade(it.id, it.with, it.name, it.mine, it.item, it.count, it.wants, it.wanted, stateOf(it.state)) }, givers,
        )
    }

    private companion object {
        fun audience(text: String) = Audience.entries.firstOrNull { it.name.equals(text, ignoreCase = true) } ?: Audience.NOBODY
        fun stateOf(text: String) = TradeState.entries.firstOrNull { it.name.equals(text, ignoreCase = true) } ?: TradeState.WITHDRAWN
    }
}
