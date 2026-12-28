package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.rules.Choice

/** Follows the same rules as backend/supabase, for tests that must run without a network. */
class InMemoryServer(var nowSeconds: Long = 0) : SessionTransport {
    private class Session(val id: String, val code: String, val seed: Long, val size: Int, val rulesVersion: Int) {
        val members = mutableListOf<String>()
        val seen = mutableMapOf<String, Long>()
        val actions = mutableListOf<ActionRow>()
        val times = mutableMapOf<Int, Long>()
        val checks = mutableMapOf<Pair<Int, Int>, String>()
    }

    private val players = mutableMapOf<Identity, String>()
    private val sessions = mutableMapOf<String, Session>()
    var nextSeed = 1L

    override fun register(name: String): Identity =
        Identity("player${players.size}", "secret${players.size}").also { players[it] = name }

    override fun create(identity: Identity, rulesVersion: Int, size: Int): SessionInfo {
        val n = sessions.size
        val s = Session("session$n", "CODE%02d".format(n), nextSeed, size, rulesVersion)
        s.members += identity.playerId
        s.seen[identity.playerId] = nowSeconds
        sessions[s.id] = s
        return s.info(identity)
    }

    override fun join(identity: Identity, code: String, rulesVersion: Int): SessionInfo {
        val s = sessions.values.firstOrNull { it.code == code } ?: fail(SessionException.Reason.CODE_NOT_FOUND)
        if (identity.playerId !in s.members) {
            if (s.members.size >= s.size) fail(SessionException.Reason.SESSION_FULL)
            if (s.rulesVersion != rulesVersion) fail(SessionException.Reason.OTHER_VERSION)
            s.members += identity.playerId
        }
        s.seen[identity.playerId] = nowSeconds
        return s.info(identity)
    }

    override fun poll(identity: Identity, sessionId: String, afterSeq: Int): Snapshot {
        val s = own(identity, sessionId)
        s.seen[identity.playerId] = nowSeconds
        val open = s.actions.maxOfOrNull { it.round } ?: 0
        return Snapshot(
            playing = s.members.size == s.size,
            members = s.members.mapIndexed { seat, id ->
                val name = players.entries.first { it.key.playerId == id }.value
                Member(seat, name, (nowSeconds - s.seen.getValue(id)).toInt())
            },
            actions = s.actions.filter { it.seq > afterSeq },
            checks = s.checks.map { CheckRow(it.key.first, it.key.second, it.value) },
            openRound = open,
            openRoundSeconds = s.times[open]?.let { (nowSeconds - it).toInt() } ?: 0,
        )
    }

    override fun act(identity: Identity, sessionId: String, round: Int, choice: Choice) {
        val s = own(identity, sessionId)
        if (s.members.size < s.size) fail(SessionException.Reason.NOT_ALLOWED)
        s.add(round, s.members.indexOf(identity.playerId), choice, automatic = false)
    }

    override fun check(identity: Identity, sessionId: String, round: Int, checksum: String) {
        val s = own(identity, sessionId)
        s.checks[round to s.members.indexOf(identity.playerId)] = checksum
    }

    override fun fillMissing(identity: Identity, sessionId: String, round: Int): Boolean {
        val s = own(identity, sessionId)
        val since = s.times[round] ?: return false
        if (nowSeconds - since < SessionTransport.FILL_SECONDS) return false
        s.members.indices.forEach { s.add(round, it, Choice.GUARD, automatic = true) }
        return true
    }

    private fun Session.add(round: Int, seat: Int, choice: Choice, automatic: Boolean) {
        if (actions.any { it.round == round && it.seat == seat }) return
        actions += ActionRow(actions.size + 1, round, seat, choice, automatic)
        times.putIfAbsent(round, nowSeconds)
    }

    private fun Session.info(identity: Identity) = SessionInfo(id, code, seed, size, members.indexOf(identity.playerId))

    private fun own(identity: Identity, sessionId: String): Session =
        sessions[sessionId]?.takeIf { identity in players && identity.playerId in it.members }
            ?: fail(SessionException.Reason.NOT_ALLOWED)

    private fun fail(reason: SessionException.Reason): Nothing = throw SessionException(reason)
}
