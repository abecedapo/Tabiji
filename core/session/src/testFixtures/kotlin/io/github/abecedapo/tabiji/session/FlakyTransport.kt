package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.rules.Choice
import java.io.IOException
import java.util.Random

/** A bad connection: requests vanish, answers vanish, calls arrive twice, old answers turn up late. */
class FlakyTransport(
    private val real: SessionTransport,
    private val random: Random,
    var troublePercent: Int,
) : SessionTransport {
    var offline = false
    private val oldSnapshots = mutableListOf<Snapshot>()

    private fun <T> through(call: () -> T): T {
        if (offline || random.nextInt(100) < troublePercent) throw IOException("request lost")
        val answer = call()
        if (random.nextInt(100) < troublePercent) call()
        if (random.nextInt(100) < troublePercent) throw IOException("answer lost")
        return answer
    }

    override fun register(name: String) = real.register(name)
    override fun create(identity: Identity, rulesVersion: Int, size: Int) = real.create(identity, rulesVersion, size)
    override fun join(identity: Identity, code: String, rulesVersion: Int) = real.join(identity, code, rulesVersion)

    override fun poll(identity: Identity, sessionId: String, afterSeq: Int): Snapshot {
        val fresh = through { real.poll(identity, sessionId, afterSeq) }
        oldSnapshots += fresh
        return if (random.nextInt(100) < troublePercent) oldSnapshots[random.nextInt(oldSnapshots.size)] else fresh
    }

    override fun act(identity: Identity, sessionId: String, round: Int, choice: Choice) =
        through { real.act(identity, sessionId, round, choice) }

    override fun check(identity: Identity, sessionId: String, round: Int, checksum: String) =
        through { real.check(identity, sessionId, round, checksum) }

    override fun fillMissing(identity: Identity, sessionId: String, round: Int) =
        through { real.fillMissing(identity, sessionId, round) }
}
