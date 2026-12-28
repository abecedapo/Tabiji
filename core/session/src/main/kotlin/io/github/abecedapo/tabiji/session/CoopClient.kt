package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.RoundResult
import java.io.IOException

enum class Trouble {
    NONE,

    /** The last call did not get through. The client keeps trying. */
    RECONNECTING,

    /** The phones still disagree after rebuilding from the same list. This is a bug to report. */
    DISAGREEMENT,

    /** The fight no longer exists on the server. */
    GONE,
}

data class CoopView(
    val info: SessionInfo,
    val playing: Boolean,
    val members: List<Member>,
    val fight: FightState,
    val results: List<RoundResult>,
    val myChoice: Choice?,
    val waitingFor: List<Int>,
    val trouble: Trouble,
    /** Seconds until the server guards for whoever is still missing, once someone has chosen. */
    val autoGuardIn: Int? = null,
)

/**
 * One phone's side of a shared fight. Call [tick] about once a second, always from the same
 * thread. [choose] may be called from any thread. Creating a new client with the same [info]
 * continues the fight, which is how a closed app comes back.
 */
class CoopClient(
    private val transport: SessionTransport,
    private val identity: Identity,
    val info: SessionInfo,
) {
    private data class Pending(val round: Int, val choice: Choice)

    private val ledger = RoundLedger(info.seed, info.size)

    @Volatile
    private var pending: Pending? = null

    private var playing = false
    private var members = emptyList<Member>()
    private var reported: Pair<Int, String>? = null
    private var rebuilds = 0
    private var trouble = Trouble.NONE
    private var newest: Snapshot? = null

    /** Remembers the choice and sends it on the next [tick], however long that takes. */
    fun choose(round: Int, choice: Choice) {
        if (pending?.round != round) pending = Pending(round, choice)
    }

    fun view(): CoopView {
        val fight = ledger.state
        val sent = ledger.choicesIn(fight.round)
        val mine = sent[info.seat] ?: pending?.takeIf { it.round == fight.round }?.choice
        return CoopView(
            info = info,
            playing = playing,
            members = members,
            fight = fight,
            results = ledger.results,
            myChoice = mine,
            waitingFor = if (playing) fight.activeSeats.filter { it !in sent } else emptyList(),
            trouble = trouble,
            autoGuardIn = newest?.takeIf { it.openRound == fight.round && !fight.over }
                ?.let { maxOf(0, SessionTransport.FILL_SECONDS - it.openRoundSeconds) },
        )
    }

    fun tick(): CoopView {
        if (trouble == Trouble.GONE) return view()
        trouble = try {
            sync()
        } catch (_: IOException) {
            Trouble.RECONNECTING
        } catch (e: SessionException) {
            if (e.reason == SessionException.Reason.NOT_ALLOWED) Trouble.GONE else Trouble.RECONNECTING
        }
        return view()
    }

    private fun sync(): Trouble {
        pending?.let { p ->
            if (p.round == ledger.state.round && info.seat !in ledger.choicesIn(p.round)) {
                transport.act(identity, info.sessionId, p.round, p.choice)
            }
        }
        val snapshot = transport.poll(identity, info.sessionId, ledger.contiguous)
        newest = snapshot
        playing = playing || snapshot.playing
        if (snapshot.members.isNotEmpty()) members = snapshot.members
        if (snapshot.playing) ledger.party = List(info.size) { seat -> snapshot.members.firstOrNull { it.seat == seat }?.fighter?.loadout ?: Loadout() }
        ledger.absorb(snapshot.actions)

        val disagreement = compare(snapshot.checks)
        report()
        askToFill(snapshot)
        return disagreement
    }

    private fun report() {
        val last = ledger.results.lastOrNull() ?: return
        val mine = last.round to last.state.checksum()
        if (mine == reported) return
        transport.check(identity, info.sessionId, mine.first, mine.second)
        reported = mine
    }

    private fun compare(checks: List<CheckRow>): Trouble {
        // Only each phone's newest report counts. A repaired phone leaves its old wrong one behind.
        val newest = checks.filter { it.seat != info.seat }.groupBy { it.seat }.values.map { rows -> rows.maxBy { it.round } }
        val differs = newest.any { row ->
            val mine = ledger.checksumAfter(row.round)
            mine != null && mine != row.checksum
        }
        if (!differs) {
            rebuilds = 0
            return Trouble.NONE
        }
        rebuilds++
        // Fetch first: if the call fails, the fight on screen stays as it was.
        val everything = transport.poll(identity, info.sessionId, 0).actions
        ledger.reset()
        ledger.absorb(everything)
        reported = null
        return if (rebuilds > MAX_REBUILDS) Trouble.DISAGREEMENT else Trouble.NONE
    }

    private fun askToFill(snapshot: Snapshot) {
        val round = ledger.state.round
        val waiting = !ledger.state.over && !Fight.isComplete(ledger.state, ledger.choicesIn(round))
        if (waiting && snapshot.openRound == round && snapshot.openRoundSeconds >= SessionTransport.FILL_SECONDS) {
            transport.fillMissing(identity, info.sessionId, round)
        }
    }

    internal fun damageStateForTest(change: (FightState) -> FightState) = ledger.damageStateForTest(change)

    private companion object {
        const val MAX_REBUILDS = 5
    }
}
