package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card

/**
 * Turns the numbered list of moves into a game. The list is the only truth: the game can be
 * thrown away and rebuilt from it at any time.
 */
internal class RoundLedger<S, R>(private val rules: Rounds<S, R>, private val seed: Long, participants: Int) {
    private val rows = sortedMapOf<Int, ActionRow>()
    private val played = mutableListOf<R>()

    /** What everyone brought along. Known as soon as everyone is there, before the first choice. */
    var party: List<Card?> = List(participants) { null }
        set(value) {
            if (value == field) return
            field = value
            reset()
        }

    var state: S = rules.start(seed, party)
        private set

    val results: List<R> get() = played.toList()

    /** The last number up to which nothing is missing. */
    var contiguous: Int = 0
        private set

    fun absorb(incoming: List<ActionRow>) {
        incoming.forEach { rows[it.seq] = it }
        while (rows.containsKey(contiguous + 1)) contiguous++
        advance()
    }

    fun movesIn(round: Int): Map<Int, String> =
        rows.values.filter { it.round == round && it.seq <= contiguous }.associate { it.seat to it.move }

    fun checksumAfter(round: Int): String? = played.firstOrNull { rules.roundOf(it) == round }?.let { rules.checksum(rules.after(it)) }

    fun reset() {
        rows.clear()
        played.clear()
        contiguous = 0
        state = rules.start(seed, party)
    }

    private fun advance() {
        while (!rules.over(state)) {
            val moves = movesIn(rules.round(state))
            if (rules.seats(state).any { it !in moves }) return
            val result = rules.resolve(state, moves)
            played += result
            state = rules.after(result)
        }
    }

    /** Only for tests: pretends this phone made a calculation error. */
    internal fun damageStateForTest(change: (S) -> S) {
        state = change(state)
    }
}
