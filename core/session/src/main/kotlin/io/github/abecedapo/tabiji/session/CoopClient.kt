package io.github.abecedapo.tabiji.session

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

data class CoopView<S, R>(
    val info: SessionInfo,
    val playing: Boolean,
    val members: List<Member>,
    val state: S,
    val round: Int,
    val over: Boolean,
    /** Equal on both devices as long as nothing went wrong. */
    val checksum: String,
    val results: List<R>,
    val myMove: String?,
    val waitingFor: List<Int>,
    val trouble: Trouble,
    /** Seconds until the server guards for whoever is still missing, once someone has chosen. */
    val autoGuardIn: Int? = null,
)

/**
 * One device's side of a shared game. Call [tick] about once a second, always from the same
 * thread. [move] may be called from any thread. Creating a new client with the same [info]
 * continues the game, which is how a closed app comes back.
 */
class CoopClient<S, R>(
    private val transport: SessionTransport,
    private val identity: Identity,
    val info: SessionInfo,
    private val rules: Rounds<S, R>,
) {
    private data class Pending(val round: Int, val move: String)

    private val ledger = RoundLedger(rules, info.seed, info.size)

    @Volatile
    private var pending: Pending? = null

    private var playing = false
    private var members = emptyList<Member>()
    private var reported: Pair<Int, String>? = null
    private var rebuilds = 0
    private var trouble = Trouble.NONE
    private var newest: Snapshot? = null

    /** Remembers the move and sends it on the next [tick], however long that takes. */
    fun move(round: Int, move: String) {
        if (pending?.round != round) pending = Pending(round, move)
    }

    fun view(): CoopView<S, R> {
        val state = ledger.state
        val round = rules.round(state)
        val sent = ledger.movesIn(round)
        val mine = sent[info.seat] ?: pending?.takeIf { it.round == round }?.move
        return CoopView(
            info = info,
            playing = playing,
            members = members,
            state = state,
            round = round,
            over = rules.over(state),
            checksum = rules.checksum(state),
            results = ledger.results,
            myMove = mine,
            waitingFor = if (playing) rules.seats(state).filter { it !in sent } else emptyList(),
            trouble = trouble,
            autoGuardIn = newest?.takeIf { rules.fills && it.openRound == round && !rules.over(state) }
                ?.let { maxOf(0, SessionTransport.FILL_SECONDS - it.openRoundSeconds) },
        )
    }

    fun tick(): CoopView<S, R> {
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
            if (p.round == rules.round(ledger.state) && info.seat !in ledger.movesIn(p.round)) {
                transport.act(identity, info.sessionId, p.round, p.move)
            }
        }
        val snapshot = transport.poll(identity, info.sessionId, ledger.contiguous)
        newest = snapshot
        playing = playing || snapshot.playing
        if (snapshot.members.isNotEmpty()) members = snapshot.members
        if (snapshot.playing) ledger.party = List(info.size) { seat -> snapshot.members.firstOrNull { it.seat == seat }?.fighter }
        ledger.absorb(snapshot.actions)

        val disagreement = compare(snapshot.checks)
        report()
        askToFill(snapshot)
        return disagreement
    }

    private fun report() {
        val last = ledger.results.lastOrNull() ?: return
        val mine = rules.roundOf(last) to rules.checksum(rules.after(last))
        if (mine == reported) return
        transport.check(identity, info.sessionId, mine.first, mine.second)
        reported = mine
    }

    private fun compare(checks: List<CheckRow>): Trouble {
        // Only each phone's newest report counts. A repaired phone leaves its old wrong one behind.
        val newest = checks.filter { it.seat != info.seat }.groupBy { it.seat }.values.map { rows -> rows.maxBy { it.round } }
        // Whoever reports a round had all its moves, and they are in the same answer. So a round that this phone could not
        // finish with them is a difference as well: it may be waiting for somebody who has fallen everywhere else.
        val differs = newest.any { row -> ledger.checksumAfter(row.round) != row.checksum }
        if (!differs) {
            rebuilds = 0
            return Trouble.NONE
        }
        rebuilds++
        // Fetch first: if the call fails, the game on screen stays as it was.
        val everything = transport.poll(identity, info.sessionId, 0).actions
        ledger.reset()
        ledger.absorb(everything)
        reported = null
        return if (rebuilds > MAX_REBUILDS) Trouble.DISAGREEMENT else Trouble.NONE
    }

    private fun askToFill(snapshot: Snapshot) {
        if (!rules.fills) return
        val round = rules.round(ledger.state)
        val sent = ledger.movesIn(round)
        val waiting = rules.seats(ledger.state).any { it !in sent }
        // Whoever has fallen cannot choose. If everyone else is gone as well, nobody would ever open the round.
        if (playing && waiting && info.seat !in rules.seats(ledger.state) && info.seat !in sent && snapshot.members.filter { it.seat != info.seat }.all { it.idleSeconds >= SessionTransport.FILL_SECONDS }) {
            transport.act(identity, info.sessionId, round, "GUARD")
        }
        if (waiting && snapshot.openRound == round && snapshot.openRoundSeconds >= SessionTransport.FILL_SECONDS) {
            transport.fillMissing(identity, info.sessionId, round)
        }
    }

    internal fun damageStateForTest(change: (S) -> S) = ledger.damageStateForTest(change)

    private companion object {
        const val MAX_REBUILDS = 5
    }
}
