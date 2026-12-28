package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Report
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
