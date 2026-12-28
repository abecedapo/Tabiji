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

/** Follows the same rules as backend/supabase, for tests that must run without a network. */
class InMemoryServer(var nowSeconds: Long = 0) : GameServer {
    private class Session(val id: String, val code: String, val seed: Long, val size: Int, val rulesVersion: Int, val foe: String = "boar", val duo: Duo? = null) {
        val members = mutableListOf<String>()
        val fighters = mutableMapOf<String, Card?>()
        val seen = mutableMapOf<String, Long>()
        val actions = mutableListOf<ActionRow>()
        val times = mutableMapOf<Int, Long>()
        val checks = mutableMapOf<Pair<Int, Int>, String>()
    }

    private class Duo(val id: String, val players: List<String>) {
        val steps = mutableListOf<Pair<String, String>>()
        val votes = mutableMapOf<Pair<String, String>, String>()
        val helps = mutableListOf<Pair<String, Help>>()
        var timer: Triple<Int, Long, String>? = null
        fun friendOf(player: String) = players.first { it != player }
    }

    private class Stored(val sender: String, val receiver: String, val parcel: Parcel, var taken: Boolean = false)

    private val duos = mutableListOf<Duo>()
    private val duoCodes = mutableMapOf<String, String>()
    private val gifts = mutableListOf<Stored>()
    private val studies = mutableMapOf<String, CloudStudy>()
    private val saves = mutableMapOf<String, CloudSave>()
    private val deviceCodes = mutableMapOf<String, String>()
    private val cards = mutableMapOf<String, Card>()
    private val lastSeen = mutableMapOf<String, Long>()
    private var counter = 0

    private val players = mutableMapOf<Identity, String>()
    private val sessions = mutableMapOf<String, Session>()
    var nextSeed = 1L

    override fun register(name: String): Identity =
        Identity("player${players.size}", "secret${players.size}").also { players[it] = name }

    override fun create(identity: Identity, rulesVersion: Int, size: Int, fighter: Card?): SessionInfo = open(identity, rulesVersion, size, fighter, "boar", null)

    private fun open(identity: Identity, rulesVersion: Int, size: Int, fighter: Card?, foe: String, duo: Duo?): SessionInfo {
        val n = sessions.size
        val s = Session("session$n", "CODE%02d".format(n), nextSeed, size, rulesVersion, foe, duo)
        s.members += identity.playerId
        s.fighters[identity.playerId] = fighter
        s.seen[identity.playerId] = nowSeconds
        sessions[s.id] = s
        return s.info(identity)
    }

    override fun join(identity: Identity, code: String, rulesVersion: Int, fighter: Card?): SessionInfo {
        val s = sessions.values.firstOrNull { it.code == code } ?: fail(SessionException.Reason.CODE_NOT_FOUND)
        if (identity.playerId !in s.members) {
            if (s.members.size >= s.size) fail(SessionException.Reason.SESSION_FULL)
            if (s.rulesVersion != rulesVersion) fail(SessionException.Reason.OTHER_VERSION)
            s.members += identity.playerId
            s.fighters[identity.playerId] = fighter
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
                Member(seat, name, (nowSeconds - s.seen.getValue(id)).toInt(), s.fighters[id])
            },
            actions = s.actions.filter { it.seq > afterSeq },
            checks = s.checks.map { CheckRow(it.key.first, it.key.second, it.value) },
            openRound = open,
            openRoundSeconds = s.times[open]?.let { (nowSeconds - it).toInt() } ?: 0,
        )
    }

    override fun act(identity: Identity, sessionId: String, round: Int, move: String) {
        val s = own(identity, sessionId)
        if (s.members.size < s.size) fail(SessionException.Reason.NOT_ALLOWED)
        s.add(round, s.members.indexOf(identity.playerId), move, automatic = false)
    }

    override fun check(identity: Identity, sessionId: String, round: Int, checksum: String) {
        val s = own(identity, sessionId)
        s.checks[round to s.members.indexOf(identity.playerId)] = checksum
    }

    override fun fillMissing(identity: Identity, sessionId: String, round: Int): Boolean {
        val s = own(identity, sessionId)
        val since = s.times[round] ?: return false
        if (nowSeconds - since < SessionTransport.FILL_SECONDS) return false
        s.members.indices.forEach { s.add(round, it, "GUARD", automatic = true) }
        return true
    }

    private fun Session.add(round: Int, seat: Int, move: String, automatic: Boolean) {
        if (actions.any { it.round == round && it.seat == seat }) return
        actions += ActionRow(actions.size + 1, round, seat, move, automatic)
        times.putIfAbsent(round, nowSeconds)
    }

    private fun Session.info(identity: Identity) = SessionInfo(id, code, seed, size, members.indexOf(identity.playerId), foe)

    private fun known(identity: Identity) = if (identity in players) identity.playerId else fail(SessionException.Reason.NOT_ALLOWED)
    private fun duoOf(player: String) = duos.firstOrNull { player in it.players }

    override fun inviteFriend(identity: Identity): String {
        val me = known(identity)
        if (duoOf(me) != null) fail(SessionException.Reason.ALREADY_PAIRED)
        return duoCodes.entries.firstOrNull { it.value == me }?.key ?: "DUO%03d".format(counter++).also { duoCodes[it] = me }
    }

    override fun acceptFriend(identity: Identity, code: String) {
        val me = known(identity)
        val host = duoCodes[code] ?: fail(SessionException.Reason.CODE_NOT_FOUND)
        if (host == me) fail(SessionException.Reason.OWN_CODE)
        if (duoOf(me)?.friendOf(me) == host) return
        if (duoOf(me) != null) fail(SessionException.Reason.ALREADY_PAIRED)
        if (duoOf(host) != null) fail(SessionException.Reason.SESSION_FULL)
        duos += Duo("duo${counter++}", listOf(host, me))
    }

    override fun leaveFriend(identity: Identity) {
        val me = known(identity)
        duos.removeAll { me in it.players }
        duoCodes.values.removeAll { it == me }
    }

    override fun sync(identity: Identity, report: Report): Post {
        val me = known(identity)
        cards[me] = report.card
        players.keys.filter { it.playerId == me }.forEach { players[it] = report.card.name }
        lastSeen[me] = nowSeconds
        val duo = duoOf(me)
        duo?.let { d ->
            report.steps.forEach { s -> if (d.steps.none { it.second == s }) d.steps += me to s }
            report.votes.forEach { (step, option) -> d.votes[me to step] = option }
        }
        return Post(
            duo?.let { d ->
                val friend = d.friendOf(me)
                val name = players.entries.first { it.key.playerId == friend }.value
                Letter(
                    d.id, cards[friend] ?: Card(name),
                    d.steps.withIndex().filter { it.index + 1 > report.after }.map { SharedStep(it.index + 1, it.value.second, it.value.first == me) },
                    d.votes.filterKeys { it.first == friend }.map { FriendVote(it.key.second, it.value) },
                    (nowSeconds - (lastSeen[friend] ?: 0)).toInt(),
                    waiting(d)?.takeIf { it.members.single() == friend }?.foe,
                    d.helps.map { (asker, help) -> help.copy(mine = asker == me) },
                    d.timer?.takeIf { it.second > nowSeconds - 600 }?.let { SharedTimer(it.first, (it.second - nowSeconds).toInt(), it.third == me) },
                )
            },
            gifts.filter { it.sender == me || it.receiver == me }.map { Gift(it.parcel.id, it.parcel.item, it.parcel.count, it.parcel.note, it.sender == me, it.taken) },
        )
    }

    private fun waiting(duo: Duo) = sessions.values.lastOrNull { it.duo === duo && it.members.size < it.size && nowSeconds - it.seen.values.max() < 15 }

    override fun sendGift(identity: Identity, parcel: Parcel) {
        val me = known(identity)
        if (gifts.any { it.parcel.id == parcel.id }) return
        val duo = duoOf(me) ?: fail(SessionException.Reason.NO_FRIEND)
        gifts += Stored(me, duo.friendOf(me), parcel)
    }

    override fun takeGift(identity: Identity, gift: String) {
        val me = known(identity)
        gifts.firstOrNull { it.parcel.id == gift && it.receiver == me }?.taken = true
    }

    override fun meet(identity: Identity, rulesVersion: Int, fighter: Card, foe: String): SessionInfo {
        val me = known(identity)
        val duo = duoOf(me) ?: fail(SessionException.Reason.NO_FRIEND)
        val open = waiting(duo)?.takeIf { it.foe == foe } ?: return open(identity, rulesVersion, 2, fighter, foe, duo)
        return if (open.members.single() == me) open.info(identity) else join(identity, open.code, rulesVersion, fighter)
    }

    override fun putSave(identity: Identity, base: Int, label: String, data: String): PutAnswer {
        val me = known(identity)
        val old = saves[me]
        if (old != null && old.data != data && old.revision != base) return PutAnswer(false, old.revision, old.label)
        val new = if (old?.data == data) old else CloudSave((old?.revision ?: 0) + 1, label, data)
        saves[me] = new
        return PutAnswer(true, new.revision, new.label)
    }

    override fun getSave(identity: Identity, have: Int): CloudSave? =
        saves[known(identity)]?.let { if (it.revision == have) it.copy(data = null) else it }

    override fun putStudy(identity: Identity, base: Int, data: String): StudyAnswer {
        val me = known(identity)
        val old = studies[me]
        if (old != null && old.data != data && old.revision != base) return StudyAnswer(false, old.revision)
        val new = if (old?.data == data) old else CloudStudy((old?.revision ?: 0) + 1, data)
        studies[me] = new
        return StudyAnswer(true, new.revision)
    }

    override fun getStudy(identity: Identity, have: Int): CloudStudy? =
        studies[known(identity)]?.let { if (it.revision == have) it.copy(data = null) else it }

    override fun askHelp(identity: Identity, id: String, card: String) {
        val me = known(identity)
        val duo = duoOf(me) ?: fail(SessionException.Reason.NO_FRIEND)
        if (duo.helps.any { (asker, h) -> h.id == id || (asker == me && h.card == card && h.text == null) }) return
        duo.helps += me to Help(id, card, mine = true)
    }

    private fun change(identity: Identity, id: String, fits: (String, Help) -> Boolean, new: (Help) -> Help) {
        val helps = duoOf(known(identity))?.helps ?: return
        helps.replaceAll { (asker, h) -> if (h.id == id && fits(asker, h)) asker to new(h) else asker to h }
    }

    override fun answerHelp(identity: Identity, id: String, text: String) =
        change(identity, id, { asker, h -> asker != identity.playerId && h.text == null && text.isNotBlank() }) { it.copy(text = text.trim().take(140)) }

    override fun solveHelp(identity: Identity, id: String) =
        change(identity, id, { asker, h -> asker == identity.playerId && h.text != null }) { it.copy(solved = true) }

    override fun startTimer(identity: Identity, minutes: Int) {
        val me = known(identity)
        val duo = duoOf(me) ?: return
        if ((duo.timer?.second ?: 0) <= nowSeconds) duo.timer = Triple(minutes, nowSeconds + minutes * 60, me)
    }

    override fun stopTimer(identity: Identity) {
        val duo = duoOf(known(identity)) ?: return
        if ((duo.timer?.second ?: 0) > nowSeconds) duo.timer = null
    }

    override fun inviteDevice(identity: Identity): String = "DEVICE%02d".format(counter++).also { deviceCodes[it] = known(identity) }

    override fun claimDevice(code: String): Identity {
        val player = deviceCodes.remove(code) ?: fail(SessionException.Reason.CODE_NOT_FOUND)
        return Identity(player, "device${counter++}").also { new -> players[new] = players.entries.first { it.key.playerId == player }.value }
    }

    private fun own(identity: Identity, sessionId: String): Session =
        sessions[sessionId]?.takeIf { identity in players && identity.playerId in it.members }
            ?: fail(SessionException.Reason.NOT_ALLOWED)

    private fun fail(reason: SessionException.Reason): Nothing = throw SessionException(reason)
}
