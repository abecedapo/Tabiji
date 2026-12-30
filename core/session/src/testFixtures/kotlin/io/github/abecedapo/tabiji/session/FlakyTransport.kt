package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Deal
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Report
import io.github.abecedapo.tabiji.world.Sheet
import io.github.abecedapo.tabiji.world.TradeState
import java.io.IOException
import java.util.Random

/** A bad connection: requests vanish, answers vanish, calls arrive twice, old answers turn up late. */
class FlakyTransport(
    private val real: GameServer,
    private val random: Random,
    var troublePercent: Int,
) : GameServer {
    var offline = false
    private val oldSnapshots = mutableMapOf<String, MutableList<Snapshot>>()

    private fun <T> through(call: () -> T): T {
        if (offline || random.nextInt(100) < troublePercent) throw IOException("request lost")
        val answer = call()
        if (random.nextInt(100) < troublePercent) call()
        if (random.nextInt(100) < troublePercent) throw IOException("answer lost")
        return answer
    }

    override fun register(name: String) = real.register(name)
    override fun create(identity: Identity, rulesVersion: Int, size: Int, fighter: Card?) = real.create(identity, rulesVersion, size, fighter)
    override fun join(identity: Identity, code: String, rulesVersion: Int, fighter: Card?) = real.join(identity, code, rulesVersion, fighter)
    override fun inviteFriend(identity: Identity) = through { real.inviteFriend(identity) }
    override fun acceptFriend(identity: Identity, code: String) = through { real.acceptFriend(identity, code) }
    override fun leaveFriend(identity: Identity) = through { real.leaveFriend(identity) }
    override fun sync(identity: Identity, report: Report) = through { real.sync(identity, report) }
    override fun sendGift(identity: Identity, parcel: Parcel) = through { real.sendGift(identity, parcel) }
    override fun takeGift(identity: Identity, gift: String) = through { real.takeGift(identity, gift) }
    override fun meet(identity: Identity, rulesVersion: Int, fighter: Card, foe: String) = through { real.meet(identity, rulesVersion, fighter, foe) }
    override fun putSave(identity: Identity, base: Int, label: String, data: String) = through { real.putSave(identity, base, label, data) }
    override fun getSave(identity: Identity, have: Int) = through { real.getSave(identity, have) }
    override fun putStudy(identity: Identity, base: Int, data: String) = through { real.putStudy(identity, base, data) }
    override fun getStudy(identity: Identity, have: Int) = through { real.getStudy(identity, have) }
    override fun askHelp(identity: Identity, id: String, card: String) = through { real.askHelp(identity, id, card) }
    override fun answerHelp(identity: Identity, id: String, text: String) = through { real.answerHelp(identity, id, text) }
    override fun solveHelp(identity: Identity, id: String) = through { real.solveHelp(identity, id) }
    override fun startTimer(identity: Identity, minutes: Int) = through { real.startTimer(identity, minutes) }
    override fun stopTimer(identity: Identity) = through { real.stopTimer(identity) }
    override fun inviteDevice(identity: Identity) = through { real.inviteDevice(identity) }
    override fun claimDevice(code: String) = real.claimDevice(code)

    override fun circle(identity: Identity, sheet: Sheet) = through { real.circle(identity, sheet) }
    override fun setHandle(identity: Identity, handle: String) = through { real.setHandle(identity, handle) }
    override fun setProfile(identity: Identity, about: String, byName: Audience, profile: Audience, presence: Audience) = through { real.setProfile(identity, about, byName, profile, presence) }
    override fun find(identity: Identity, text: String) = through { real.find(identity, text) }
    override fun askFriendship(identity: Identity, person: String, note: String) = through { real.askFriendship(identity, person, note) }
    override fun answerFriendship(identity: Identity, person: String, yes: Boolean) = through { real.answerFriendship(identity, person, yes) }
    override fun endFriendship(identity: Identity, person: String) = through { real.endFriendship(identity, person) }
    override fun block(identity: Identity, person: String, on: Boolean) = through { real.block(identity, person, on) }
    override fun report(identity: Identity, id: String, person: String, reason: Complaint, message: String?) = through { real.report(identity, id, person, reason, message) }
    override fun say(identity: Identity, id: String, person: String, text: String) = through { real.say(identity, id, person, text) }
    override fun messages(identity: Identity, person: String, after: Long) = through { real.messages(identity, person, after) }
    override fun giveTo(identity: Identity, parcel: Parcel) = through { real.giveTo(identity, parcel) }
    override fun offerTrade(identity: Identity, deal: Deal) = through { real.offerTrade(identity, deal) }
    override fun endTrade(identity: Identity, trade: String, state: TradeState) = through { real.endTrade(identity, trade, state) }
    override fun enterContest(identity: Identity, day: Long, kind: String, points: Int) = through { real.enterContest(identity, day, kind, points) }
    override fun openParty(identity: Identity, rulesVersion: Int, fighter: Card, foe: String, size: Int, friends: List<String>) = through { real.openParty(identity, rulesVersion, fighter, foe, size, friends) }
    override fun joinParty(identity: Identity, session: String, rulesVersion: Int, fighter: Card) = through { real.joinParty(identity, session, rulesVersion, fighter) }
    override fun leaveParty(identity: Identity, session: String) = through { real.leaveParty(identity, session) }
    override fun startParty(identity: Identity, session: String) = through { real.startParty(identity, session) }
    override fun makeRecovery(identity: Identity) = through { real.makeRecovery(identity) }
    override fun recover(code: String) = real.recover(code)
    override fun deleteAccount(identity: Identity) = real.deleteAccount(identity)

    override fun poll(identity: Identity, sessionId: String, afterSeq: Int): Snapshot {
        val fresh = through { real.poll(identity, sessionId, afterSeq) }
        val old = oldSnapshots.getOrPut(sessionId) { mutableListOf() }
        old += fresh
        return if (random.nextInt(100) < troublePercent) old[random.nextInt(old.size)] else fresh
    }

    override fun act(identity: Identity, sessionId: String, round: Int, move: String) =
        through { real.act(identity, sessionId, round, move) }

    override fun check(identity: Identity, sessionId: String, round: Int, checksum: String) =
        through { real.check(identity, sessionId, round, checksum) }

    override fun fillMissing(identity: Identity, sessionId: String, round: Int) =
        through { real.fillMissing(identity, sessionId, round) }
}
