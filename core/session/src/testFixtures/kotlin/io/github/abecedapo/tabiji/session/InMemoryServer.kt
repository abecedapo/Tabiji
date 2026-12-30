package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Deal
import io.github.abecedapo.tabiji.world.FriendVote
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Help
import io.github.abecedapo.tabiji.world.Letter
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Report
import io.github.abecedapo.tabiji.world.SharedStep
import io.github.abecedapo.tabiji.world.SharedTimer
import io.github.abecedapo.tabiji.world.Sheet
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState

/** Follows the same rules as backend/supabase, for tests that must run without a network. */
class InMemoryServer(var nowSeconds: Long = 0) : GameServer {
    private class Session(val id: String, val code: String, val seed: Long, var size: Int, val rulesVersion: Int, val foe: String = "boar", val duo: Duo? = null) {
        val members = mutableListOf<String>()
        val fighters = mutableMapOf<String, Card?>()
        val seen = mutableMapOf<String, Long>()
        val actions = mutableListOf<ActionRow>()
        val times = mutableMapOf<Int, Long>()
        val checks = mutableMapOf<Pair<Int, Int>, String>()
        val called = mutableSetOf<String>()
        var gathering = false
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
        val s = sessions.values.firstOrNull { it.code == code && it.called.isEmpty() } ?: fail(SessionException.Reason.CODE_NOT_FOUND)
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
            playing = !s.gathering && s.members.size == s.size,
            size = s.size, seat = s.members.indexOf(identity.playerId),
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
        if (s.gathering || s.members.size < s.size) fail(SessionException.Reason.NOT_ALLOWED)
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

    private fun Session.info(identity: Identity) = SessionInfo(id, code, seed, size, members.indexOf(identity.playerId), foe, gathering)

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
        blocks -= host to me
        blocks -= me to host
        befriend(host, me)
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

    // ---- More friends

    private class Profile(var handle: String? = null, var handleAt: Long = 0, var about: String = "", var byName: Audience = Audience.EVERYONE, var profile: Audience = Audience.FRIENDS, var presence: Audience = Audience.FRIENDS, var sheet: Sheet? = null)
    private class Wish(val from: String, val to: String, var note: String, var declinedAt: Long? = null)
    private class Said(val seq: Long, val id: String, val from: String, val to: String, val text: String, val at: Long, var seen: Boolean = false)
    private class Bargain(val deal: Deal, val from: String, val to: String, val at: Long, var state: TradeState = TradeState.OPEN)

    private val profiles = mutableMapOf<String, Profile>()
    private val friendships = mutableSetOf<Set<String>>()
    private val wishes = mutableListOf<Wish>()
    private val blocks = mutableSetOf<Pair<String, String>>()
    private val said = mutableListOf<Said>()
    private val bargains = mutableListOf<Bargain>()
    private val scores = mutableListOf<Score>()
    private val recoveries = mutableMapOf<String, String>()
    val reports = mutableListOf<Pair<String, Complaint>>()

    private fun profile(player: String) = profiles.getOrPut(player) { Profile() }
    private fun nameOf(player: String) = players.entries.first { it.key.playerId == player }.value
    private fun tagOf(player: String) = "TAG" + player.removePrefix("player").padStart(5, 'A')
    private fun friends(a: String, b: String) = setOf(a, b) in friendships
    private fun apart(a: String, b: String) = a to b in blocks || b to a in blocks
    private fun befriend(a: String, b: String) { friendships += setOf(a, b); wishes.removeAll { setOf(it.from, it.to) == setOf(a, b) } }

    private fun person(who: String, viewer: String, relation: Relation): Person {
        val p = profile(who)
        val close = friends(who, viewer)
        val open = p.profile == Audience.EVERYONE || p.profile == Audience.FRIENDS && close
        val present = close && p.presence == Audience.FRIENDS
        return Person(
            who, nameOf(who), p.handle, tagOf(who).takeIf { close }, if (open) p.about else "",
            cards[who]?.takeIf { open }?.let { if (present) it else it.copy(place = "square") }, p.sheet?.takeIf { open }?.let { if (present) it else it.copy(region = "") },
            if (present) (nowSeconds - (lastSeen[who] ?: 0)).toInt() else null, relation,
        )
    }

    override fun circle(identity: Identity, sheet: Sheet): Circle {
        val me = known(identity)
        profile(me).sheet = sheet
        lastSeen[me] = nowSeconds
        bargains.filter { it.state == TradeState.OPEN && nowSeconds - it.at > 7 * 86_400 }.forEach { it.state = TradeState.WITHDRAWN }
        val mine = profile(me)
        return Circle(
            Me(me, tagOf(me), mine.handle, mine.about, mine.byName, mine.profile, mine.presence, me in recoveries.values),
            friendships.filter { me in it }.map { pair -> pair.first { it != me } }.sorted().map { f -> person(f, me, Relation.FRIEND).copy(companion = duoOf(me)?.friendOf(me) == f, unread = said.count { it.to == me && it.from == f && !it.seen }) },
            wishes.filter { it.from == me || it.to == me && it.declinedAt == null }.map { w -> person(if (w.from == me) w.to else w.from, me, if (w.from == me) Relation.ASKED else Relation.ASKS).copy(note = w.note) },
            blocks.filter { it.first == me }.map { Blocked(it.second, nameOf(it.second), profile(it.second).handle) },
            sessions.values.filter { s -> me in s.called && (me in s.members || s.members.size < s.size) && (s.gathering || s.size == 2) && nowSeconds - s.seen.getValue(s.members.first()) < 15 }
                .map { s -> Call(s.id, s.members.first(), nameOf(s.members.first()), s.foe, s.size, s.members.size, s.rulesVersion) },
            scores.filter { friends(it.player, me) && it.day >= nowSeconds / 86_400 - 1 },
            bargains.filter { me == it.from || me == it.to }.map { b -> (if (b.from == me) b.to else b.from).let { o -> Trade(b.deal.id, o, nameOf(o), b.from == me, b.deal.item, b.deal.count, b.deal.wants, b.deal.wanted, b.state) } },
            gifts.filter { it.receiver == me }.associate { it.parcel.id to nameOf(it.sender) },
        )
    }

    override fun setHandle(identity: Identity, handle: String) {
        val me = known(identity)
        val new = handle.trim().lowercase()
        val p = profile(me)
        if (p.handle == new) return
        if (!Regex("[a-z][a-z0-9_]{2,15}").matches(new) || new == "admin") fail(SessionException.Reason.BAD_NAME)
        if (p.handle != null && nowSeconds - p.handleAt in 3600..30 * 86_400) fail(SessionException.Reason.TOO_SOON)
        if (profiles.values.any { it.handle == new }) fail(SessionException.Reason.NAME_TAKEN)
        p.handle = new
        p.handleAt = nowSeconds
    }

    override fun setProfile(identity: Identity, about: String, byName: Audience, profile: Audience, presence: Audience) {
        profile(known(identity)).let { it.about = about.trim().take(140); it.byName = byName; it.profile = profile; it.presence = presence }
    }

    override fun find(identity: Identity, text: String): List<Person> {
        val me = known(identity)
        val tag = text.uppercase().filter { it.isLetterOrDigit() }
        val handle = text.trim().removePrefix("@").lowercase()
        return players.keys.map { it.playerId }.distinct().filter { it != me && !apart(it, me) }
            .filter { tagOf(it) == tag || handle.length >= 3 && profile(it).byName == Audience.EVERYONE && profile(it).handle?.startsWith(handle) == true }
            .map { p -> person(p, me, if (friends(p, me)) Relation.FRIEND else if (wishes.any { it.from == me && it.to == p }) Relation.ASKED else if (wishes.any { it.from == p && it.to == me && it.declinedAt == null }) Relation.ASKS else Relation.NONE) }
    }

    override fun askFriendship(identity: Identity, person: String, note: String) {
        val me = known(identity)
        if (person == me) fail(SessionException.Reason.OWN_CODE)
        if (friends(me, person) || apart(me, person)) return
        if (wishes.any { it.from == person && it.to == me }) return befriend(me, person)
        val old = wishes.firstOrNull { it.from == me && it.to == person }
        if (old != null && (old.declinedAt ?: Long.MAX_VALUE) > nowSeconds - 7 * 86_400) return
        wishes.remove(old)
        wishes += Wish(me, person, note.trim().take(80))
    }

    override fun answerFriendship(identity: Identity, person: String, yes: Boolean) {
        val me = known(identity)
        val wish = wishes.firstOrNull { it.from == person && it.to == me } ?: return
        if (yes) befriend(me, person) else wish.declinedAt = nowSeconds
    }

    override fun endFriendship(identity: Identity, person: String) {
        val me = known(identity)
        friendships -= setOf(me, person)
        wishes.removeAll { setOf(it.from, it.to) == setOf(me, person) }
        duos.removeAll { me in it.players && person in it.players }
        bargains.filter { it.state == TradeState.OPEN && setOf(it.from, it.to) == setOf(me, person) }.forEach { it.state = TradeState.WITHDRAWN }
    }

    override fun block(identity: Identity, person: String, on: Boolean) {
        val me = known(identity)
        if (on) { blocks += me to person; endFriendship(identity, person); said.removeAll { it.from == person && it.to == me && !it.seen } } else blocks -= me to person
    }

    override fun report(identity: Identity, id: String, person: String, reason: Complaint, message: String?) { known(identity); if (person to reason !in reports) reports += person to reason }

    override fun say(identity: Identity, id: String, person: String, text: String) {
        val me = known(identity)
        if (said.any { it.id == id }) return
        if (!friends(me, person)) fail(SessionException.Reason.NO_FRIEND)
        if (text.isNotBlank()) said += Said(said.size + 1L, id, me, person, text.trim().take(280), nowSeconds)
    }

    override fun messages(identity: Identity, person: String, after: Long): List<Message> {
        val me = known(identity)
        if (!friends(me, person)) fail(SessionException.Reason.NO_FRIEND)
        said.filter { it.to == me && it.from == person }.forEach { it.seen = true }
        return said.filter { setOf(it.from, it.to) == setOf(me, person) && it.seq > after }.map { Message(it.seq, it.id, it.from == me, it.text, (nowSeconds - it.at).toInt()) }
    }

    override fun giveTo(identity: Identity, parcel: Parcel) {
        val me = known(identity)
        if (gifts.any { it.parcel.id == parcel.id }) return
        if (!friends(me, parcel.to!!)) fail(SessionException.Reason.NO_FRIEND)
        gifts += Stored(me, parcel.to!!, parcel)
    }

    override fun offerTrade(identity: Identity, deal: Deal) {
        val me = known(identity)
        if (bargains.any { it.deal.id == deal.id }) return
        if (!friends(me, deal.with)) fail(SessionException.Reason.NO_FRIEND)
        bargains += Bargain(deal, me, deal.with, nowSeconds)
    }

    override fun endTrade(identity: Identity, trade: String, state: TradeState): TradeState {
        val me = known(identity)
        val b = bargains.firstOrNull { it.deal.id == trade && (it.from == me || it.to == me) } ?: return TradeState.WITHDRAWN
        if (b.state != TradeState.OPEN) return b.state
        if (me == b.to && state in setOf(TradeState.DONE, TradeState.DECLINED) || me == b.from && state == TradeState.WITHDRAWN) b.state = state else fail(SessionException.Reason.NOT_ALLOWED)
        return b.state
    }

    override fun enterContest(identity: Identity, day: Long, kind: String, points: Int) {
        val me = known(identity)
        if (scores.none { it.player == me && it.day == day && it.kind == kind }) scores += Score(me, day, kind, points)
    }

    override fun openParty(identity: Identity, rulesVersion: Int, fighter: Card, foe: String, size: Int, friends: List<String>): SessionInfo {
        val me = known(identity)
        if (friends.any { !friends(me, it) }) fail(SessionException.Reason.NO_FRIEND)
        sessions.values.removeAll { it.called.isNotEmpty() && it.members.first() == me && it.members.size < it.size }
        val info = open(identity, rulesVersion, size, fighter, foe, null)
        val s = sessions.getValue(info.sessionId)
        s.called += friends
        s.gathering = size > 2
        return s.info(identity)
    }

    override fun joinParty(identity: Identity, session: String, rulesVersion: Int, fighter: Card): SessionInfo {
        val me = known(identity)
        val s = sessions[session]?.takeIf { me in it.called } ?: fail(SessionException.Reason.CODE_NOT_FOUND)
        if (me !in s.members) {
            if (s.rulesVersion != rulesVersion) fail(SessionException.Reason.OTHER_VERSION)
            if (s.members.size >= s.size || s.size > 2 && !s.gathering) fail(SessionException.Reason.SESSION_FULL)
            s.members += me
            s.fighters[me] = fighter
        }
        s.seen[me] = nowSeconds
        return s.info(identity)
    }

    override fun leaveParty(identity: Identity, session: String) {
        val me = known(identity)
        val s = sessions[session]?.takeIf { it.called.isNotEmpty() } ?: return
        if (s.members.first() == me && (s.gathering || s.members.size < s.size)) sessions -= session else if (s.gathering) s.members -= me
    }

    override fun startParty(identity: Identity, session: String): SessionInfo {
        val me = known(identity)
        val s = sessions[session]?.takeIf { it.members.first() == me } ?: fail(SessionException.Reason.NOT_ALLOWED)
        if (s.gathering) {
            s.members.removeAll { it != me && nowSeconds - (s.seen[it] ?: 0) >= 15 }
            if (s.members.size < 2) fail(SessionException.Reason.NO_FRIEND)
            s.size = s.members.size
            s.gathering = false
        }
        return s.info(identity)
    }

    override fun makeRecovery(identity: Identity): String {
        val me = known(identity)
        recoveries.values.removeAll { it == me }
        return "RECOVERY%012d".format(counter++).also { recoveries[it] = me }
    }

    override fun deleteAccount(identity: Identity) {
        val me = known(identity)
        friendships.removeAll { me in it }
        duos.removeAll { me in it.players }
        wishes.removeAll { it.from == me || it.to == me }
        said.removeAll { it.from == me || it.to == me }
        bargains.removeAll { it.from == me || it.to == me }
        scores.removeAll { it.player == me }
        gifts.removeAll { it.sender == me || it.receiver == me }
        profiles -= me
        players.keys.removeAll { it.playerId == me }
    }

    override fun recover(code: String): Identity {
        val player = recoveries[code.uppercase().filter { it.isLetterOrDigit() }]?.takeIf { p -> players.keys.any { it.playerId == p } } ?: fail(SessionException.Reason.CODE_NOT_FOUND)
        return Identity(player, "device${counter++}").also { players[it] = nameOf(player) }
    }

    private fun own(identity: Identity, sessionId: String): Session =
        sessions[sessionId]?.takeIf { identity in players && identity.playerId in it.members }
            ?: fail(SessionException.Reason.NOT_ALLOWED)

    private fun fail(reason: SessionException.Reason): Nothing = throw SessionException(reason)
}
