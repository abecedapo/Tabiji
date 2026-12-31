package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.learn.Crossing
import io.github.abecedapo.tabiji.learn.CrossingState
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Locks
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Deed
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.DelveState
import io.github.abecedapo.tabiji.rules.DelveTurn
import io.github.abecedapo.tabiji.rules.DUEL_VERSION
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.DuelRound
import io.github.abecedapo.tabiji.rules.DuelState
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Haul
import io.github.abecedapo.tabiji.rules.HaulTurn
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.RULES_VERSION
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.rules.Temper
import io.github.abecedapo.tabiji.world.Card

/**
 * What a game needs so that several devices can play it from one list of moves. [S] is its state,
 * [R] what happened in a round. Everything has to follow from the seed, the party and the moves.
 */
interface Rounds<S, R> {
    /** Two devices can only play together with the same version. */
    val version: Int

    /** Whether somebody who stays away for too long can be replaced by a careful move. The server writes GUARD for them, which is a weak answer in a fight. */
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

class FightRounds(private val breed: Breed = Breed.BOAR) : Rounds<FightState, RoundResult> {
    override val version = RULES_VERSION
    override val fills = true
    override fun start(seed: Long, party: List<Card?>) = Fight.start(seed, party.map { it?.loadout ?: Loadout() }, breed)
    override fun round(state: FightState) = state.round
    override fun over(state: FightState) = state.over
    override fun seats(state: FightState) = if (state.over) emptyList() else state.activeSeats
    override fun resolve(state: FightState, moves: Map<Int, String>) = Fight.resolve(state, moves.mapValues { (_, m) -> Deed.of(m) })
    override fun roundOf(result: RoundResult) = result.round
    override fun after(result: RoundResult) = result.state
    override fun checksum(state: FightState) = state.checksum()
}

/** A move is the position of a sign. Reading takes as long as it takes, so nobody is replaced. */
class CrossingRounds(lessons: Lessons, script: String) : Rounds<CrossingState, CrossingTurn> {
    private val crossing = Crossing(lessons, script)
    override val version = lessons.version(script)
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

/** A move is what the hands of the holder do. The other one watches and talks, so nobody is replaced. */
class HaulRounds(private val temper: Temper) : Rounds<Haul, HaulTurn> {
    override val version = Haul.HAUL_VERSION
    override val fills = false
    override fun start(seed: Long, party: List<Card?>) = Haul.start(seed, temper, party.size)
    override fun round(state: Haul) = state.line.turn
    override fun over(state: Haul) = state.over
    override fun seats(state: Haul) = if (state.over) emptyList() else listOf(state.holder)
    override fun resolve(state: Haul, moves: Map<Int, String>): HaulTurn {
        val hand = Hand.entries.getOrNull(moves[state.holder]?.toIntOrNull() ?: -1) ?: Hand.HOLD
        return HaulTurn(state.line.turn, state.line.act, hand, state.answer(hand))
    }
    override fun roundOf(result: HaulTurn) = result.turn
    override fun after(result: HaulTurn) = result.state
    override fun checksum(state: Haul) = state.checksum()
}

/**
 * The way through the old mine is one long list of moves: numbers in the chambers, choices in the fights.
 * Whoever is missing for too long takes the careful way, so nobody is left alone down there.
 */
class DelveRounds(private val id: String) : Rounds<DelveState, DelveTurn> {
    private val delve = Delve(Locks)
    override val version = Delve.VERSION * 10_000 + RULES_VERSION * 100 + Locks.VERSION
    override val fills = true
    override fun start(seed: Long, party: List<Card?>) = delve.start(id, seed, party.map { it?.loadout ?: Loadout() }, party.map { it?.lessons.orEmpty().toSet() })
    override fun round(state: DelveState) = state.turn
    override fun over(state: DelveState) = state.over
    override fun seats(state: DelveState) = state.seats
    override fun resolve(state: DelveState, moves: Map<Int, String>) = delve.resolve(state, moves)
    override fun roundOf(result: DelveTurn) = result.turn
    override fun after(result: DelveTurn) = result.state
    override fun checksum(state: DelveState) = state.checksum()
}

typealias DelveTable = CoopView<DelveState, DelveTurn>
typealias HaulTable = CoopView<Haul, HaulTurn>
typealias FightClient = CoopClient<FightState, RoundResult>
typealias FightTable = CoopView<FightState, RoundResult>
typealias CrossingClient = CoopClient<CrossingState, CrossingTurn>
typealias CrossingTable = CoopView<CrossingState, CrossingTurn>

fun FightClient.answer(round: Int, deed: Deed) = move(round, deed.wire)
val FightTable.fight: FightState get() = state
val FightTable.myDeed: Deed? get() = myMove?.let(Deed::of)

/** A duel of two, with the same wooden sword for both. Whoever is missing for too long guards. */
class DuelRounds : Rounds<DuelState, DuelRound> {
    override val version = DUEL_VERSION
    override val fills = true
    override fun start(seed: Long, party: List<Card?>) = Duel.start(seed)
    override fun round(state: DuelState) = state.round
    override fun over(state: DuelState) = state.over
    override fun seats(state: DuelState) = if (state.over) emptyList() else listOf(0, 1)
    override fun resolve(state: DuelState, moves: Map<Int, String>) = Duel.resolve(state, moves.mapValues { (_, m) -> Choice.of(m) })
    override fun roundOf(result: DuelRound) = result.round
    override fun after(result: DuelRound) = result.state
    override fun checksum(state: DuelState) = state.checksum()

    companion object {
        /** Under this name the server knows a duel. */
        const val ID = "duel"
    }
}

typealias DuelTable = CoopView<DuelState, DuelRound>
