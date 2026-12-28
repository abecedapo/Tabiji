package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.learn.Crossing
import io.github.abecedapo.tabiji.learn.CrossingState
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.RULES_VERSION
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.world.Card

/**
 * What a game needs so that several devices can play it from one list of moves. [S] is its state,
 * [R] what happened in a round. Everything has to follow from the seed, the party and the moves.
 */
interface Rounds<S, R> {
    /** Two devices can only play together with the same version. */
    val version: Int

    /** Whether somebody who stays away for too long can be replaced by a careful move. */
    val fills: Boolean

    /** [party] is what everyone brought along, by seat. */
    fun start(seed: Long, party: List<Card?>): S
    fun round(state: S): Int
    fun over(state: S): Boolean

    /** Who has to move before the round can end. */
    fun seats(state: S): List<Int>
    fun resolve(state: S, moves: Map<Int, String>): R
    fun roundOf(result: R): Int
    fun after(result: R): S
    fun checksum(state: S): String
}

object FightRounds : Rounds<FightState, RoundResult> {
    override val version = RULES_VERSION
    override val fills = true
    override fun start(seed: Long, party: List<Card?>) = Fight.start(seed, party.map { it?.loadout ?: Loadout() })
    override fun round(state: FightState) = state.round
    override fun over(state: FightState) = state.over
    override fun seats(state: FightState) = if (state.over) emptyList() else state.activeSeats
    override fun resolve(state: FightState, moves: Map<Int, String>) = Fight.resolve(state, moves.mapValues { Choice.valueOf(it.value) })
    override fun roundOf(result: RoundResult) = result.round
    override fun after(result: RoundResult) = result.state
    override fun checksum(state: FightState) = state.checksum()
}

/** A move is the position of a sign. Reading takes as long as it takes, so nobody is replaced. */
class CrossingRounds(lessons: Lessons, script: String) : Rounds<CrossingState, CrossingTurn> {
    private val crossing = Crossing(lessons, script)
    override val version = lessons.version
    override val fills = false
    override fun start(seed: Long, party: List<Card?>) = crossing.start(seed, party.map { it?.lessons.orEmpty().toSet() })
    override fun round(state: CrossingState) = state.round
    override fun over(state: CrossingState) = state.over
    override fun seats(state: CrossingState) = crossing.seats(state)
    override fun resolve(state: CrossingState, moves: Map<Int, String>) = crossing.resolve(state, moves[state.reader]?.toIntOrNull() ?: -1)
    override fun roundOf(result: CrossingTurn) = result.round
    override fun after(result: CrossingTurn) = result.state
    override fun checksum(state: CrossingState) = state.checksum()
}

typealias FightClient = CoopClient<FightState, RoundResult>
typealias FightTable = CoopView<FightState, RoundResult>
typealias CrossingClient = CoopClient<CrossingState, CrossingTurn>
typealias CrossingTable = CoopView<CrossingState, CrossingTurn>

fun FightClient.choose(round: Int, choice: Choice) = move(round, choice.name)
val FightTable.fight: FightState get() = state
val FightTable.myChoice: Choice? get() = myMove?.let(Choice::valueOf)
