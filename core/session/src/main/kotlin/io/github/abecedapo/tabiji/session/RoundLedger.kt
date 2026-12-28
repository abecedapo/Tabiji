package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.RoundResult

/**
 * Turns the numbered list of choices into a fight. The list is the only truth: the fight can be
 * thrown away and rebuilt from it at any time.
 */
internal class RoundLedger(private val seed: Long, participants: Int) {
    private val rows = sortedMapOf<Int, ActionRow>()
    private val played = mutableListOf<RoundResult>()

    /** What everyone brought along. Known as soon as everyone is there, before the first choice. */
    var party: List<Loadout> = List(participants) { Loadout() }
        set(value) {
            if (value == field) return
            field = value
            reset()
        }

    var state: FightState = Fight.start(seed, party)
        private set

    val results: List<RoundResult> get() = played.toList()

    /** The last number up to which nothing is missing. */
    var contiguous: Int = 0
        private set

    fun absorb(incoming: List<ActionRow>) {
        incoming.forEach { rows[it.seq] = it }
        while (rows.containsKey(contiguous + 1)) contiguous++
        advance()
    }

    fun choicesIn(round: Int): Map<Int, Choice> =
        rows.values.filter { it.round == round && it.seq <= contiguous }.associate { it.seat to it.choice }

    fun checksumAfter(round: Int): String? = played.firstOrNull { it.round == round }?.state?.checksum()

    fun reset() {
        rows.clear()
        played.clear()
        contiguous = 0
        state = Fight.start(seed, party)
    }

    private fun advance() {
        while (!state.over) {
            val choices = choicesIn(state.round)
            if (!Fight.isComplete(state, choices)) return
            val result = Fight.resolve(state, choices)
            played += result
            state = result.state
        }
    }

    /** Only for tests: pretends this phone made a calculation error. */
    internal fun damageStateForTest(change: (FightState) -> FightState) {
        state = change(state)
    }
}
