package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Ended
import io.github.abecedapo.tabiji.learn.QuizKind
import io.github.abecedapo.tabiji.learn.Stance
import io.github.abecedapo.tabiji.learn.Stances
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Contest
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.DuelRound
import io.github.abecedapo.tabiji.rules.DuelState
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Line
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Stalk
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.session.DuelTable
import io.github.abecedapo.tabiji.world.Meeting
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Placed
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.Rival
import io.github.abecedapo.tabiji.world.Trail
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.afterDuel
import io.github.abecedapo.tabiji.world.canEnter
import io.github.abecedapo.tabiji.world.contestDay
import io.github.abecedapo.tabiji.world.enter
import io.github.abecedapo.tabiji.world.entered
import io.github.abecedapo.tabiji.world.meeting
import io.github.abecedapo.tabiji.world.ranking
import io.github.abecedapo.tabiji.world.rivals
import io.github.abecedapo.tabiji.world.trail
import io.github.abecedapo.tabiji.world.villagers
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A contest that is going on. A try that was begun counts, even if the game was closed in the middle of it. */
data class ContestRun(
    val meeting: Meeting, /** What every finished try was worth. */ val points: List<Int> = emptyList(),
    val line: Line? = null, val pulled: Pulled? = null, val stalk: Stalk? = null, /** The first sign was the fresh one. */ val right: Boolean = true, val moved: Move? = null,
    /** What it brought in the end. */
    val news: List<News>? = null,
    /** Explanations for everything that went wrong, after twelve words. */
    val ended: Ended? = null,
) {
    val discipline: Discipline get() = meeting.discipline
    val trail: Trail get() = meeting.trail(minOf(points.size, discipline.tries - 1))

    /** Which try is on, from zero. A finished one stays in sight until the player goes on. */
    val attempt: Int get() = points.size
    val sum: Int get() = points.sum()
    val over: Boolean get() = news != null
}

/** A duel, against somebody from the world or with a friend at the other end of [table]. */
data class DuelRun(
    val state: DuelState, /** Null for a friend. */ val rival: Rival?, val name: String, val key: String, val rounds: List<DuelRound> = emptyList(), val seat: Int = 0, val table: DuelTable? = null,
    val news: List<News> = emptyList(),
) {
    val waiting: Boolean get() = table?.playing == false
    val moved: Choice? get() = table?.myMove?.let(Choice::of)
}

/** Contests of the day and duels. All of it works alone, and friends only add their names to it. */
class ArenaDesk internal constructor(
    private val memory: Memory,
    private val state: MutableStateFlow<GameState>,
    private val world: World,
    private val random: Random,
    private val desk: StudyDesk,
    private val newSeed: () -> Long,
    /** There is a new result for the friends. */
    private val tell: () -> Unit,
    private val become: (Result, Boolean) -> Unit,
) {
    private val now: GameState get() = state.value

    init { desk.contested = ::answered }

    // ---- Contests

    /** The table of a day: the village, the friends who took part, and the player. */
    fun table(discipline: Discipline, day: Long, mine: Int? = null, from: GameState = now): List<Pair<Int, Placed>> {
        val hero = from.hero ?: return emptyList()
        val friends = from.circle.circle?.let { c -> c.scores.filter { it.day == day && it.kind == discipline.id }.mapNotNull { s -> c.friends.firstOrNull { it.id == s.player }?.let { Placed(it.name, s.points, friend = it.id) } } }.orEmpty()
        val me = (mine ?: world.entered(hero, discipline, day)?.points)?.let { Placed(hero.name, it, me = true) }
        return ranking(world.villagers(hero, day, discipline) + friends + listOfNotNull(me))
    }

    private fun mark(run: ContestRun, begun: Boolean) = memory.write(Memory.CONTEST, "${run.meeting.day}|${run.discipline.id}|" + (run.points + if (begun) listOf(OPEN) else emptyList()).joinToString(","))

    /** Points of the tries of today, if this contest was begun already. A try without an end is worth nothing. */
    private fun kept(discipline: Discipline, day: Long): List<Int> = memory.read(Memory.CONTEST)?.split('|')?.takeIf { it.size == 3 && it[0] == "$day" && it[1] == discipline.id }
        ?.let { parts -> parts[2].split(',').mapNotNull { it.toIntOrNull() }.map { maxOf(0, it) } }.orEmpty()

    fun canGoOn(discipline: Discipline): Boolean = now.contest?.let { it.discipline == discipline && !it.over && it.meeting.day == now.now.contestDay } == true || kept(discipline, now.now.contestDay).isNotEmpty()

    fun open(discipline: Discipline) {
        val hero = now.hero ?: return
        val day = now.now.contestDay
        if (!world.canEnter(hero, discipline) || world.entered(hero, discipline, day) != null) return
        // The one that is going on is still here.
        now.contest?.takeIf { !it.over && it.discipline == discipline && it.meeting.day == day && discipline != Discipline.WORDS }?.let { return state.update { it.copy(screen = Screen.CONTEST) } }
        val id = "contest.$day"
        if (discipline == Discipline.WORDS) {
            if (now.study.running?.let { it.kind == QuizKind.CONTEST && it.id == id } == true) return desk.goOn()
            // It was begun, and something else took its place.
            if (kept(discipline, day).isNotEmpty()) return finish(ContestRun(world.meeting(day, discipline), listOf(0)))
            if (!desk.startContest(id, discipline.title, discipline.tries)) return
            return mark(ContestRun(world.meeting(day, discipline)), begun = true)
        }
        val run = ContestRun(world.meeting(day, discipline), kept(discipline, day).take(discipline.tries))
        if (run.attempt >= discipline.tries) finish(run) else state.update { it.copy(screen = Screen.CONTEST, contest = run) }
    }

    private fun change(change: (ContestRun) -> ContestRun) = state.update { s -> s.copy(contest = s.contest?.let(change)) }

    /** The next fish is on the hook. */
    fun cast() {
        val run = now.contest?.takeIf { it.discipline == Discipline.FISHING && !it.over && it.line?.over != false && it.attempt < it.discipline.tries } ?: return
        mark(run, begun = true)
        change { it.copy(line = Angling.hooked(Contest.seed(run.meeting.day, run.discipline, run.attempt), run.meeting.fish[run.attempt].temper, Contest.TACKLE), pulled = null) }
    }

    fun hand(hand: Hand) {
        val run = now.contest ?: return
        val line = run.line?.takeIf { !it.over } ?: return
        val after = Angling.answer(line, hand)
        scored(run.copy(line = after, pulled = Pulled(line.act, hand)), if (after.over) Contest.points(after) else null)
    }

    /** Which of the two signs is followed. */
    fun sign(first: Boolean) {
        val run = now.contest?.takeIf { it.discipline == Discipline.TRACKING && !it.over && it.stalk?.over != false && it.attempt < it.discipline.tries } ?: return
        mark(run, begun = true)
        val good = first == run.trail.freshFirst
        change { it.copy(stalk = Tracking.start(run.trail.seed, run.trail.quarry.beast, Contest.SKILL, Contest.AIM, quiet = false, lost = if (good) 0 else 3), right = good, moved = null) }
    }

    fun move(move: Move) {
        val run = now.contest ?: return
        val stalk = run.stalk?.takeIf { !it.over } ?: return
        val after = Tracking.move(stalk, move)
        scored(run.copy(stalk = after, moved = move), if (after.over) Contest.points(after) else null)
    }

    private fun scored(run: ContestRun, points: Int?) {
        if (points == null) return change { run }
        val after = run.copy(points = run.points + points)
        mark(after, begun = false)
        if (after.attempt >= run.discipline.tries) finish(after) else change { after }
    }

    /** Away from what just ended, to the next try. */
    fun next() = change { if (it.over) it else it.copy(line = null, pulled = null, stalk = null, right = true, moved = null) }

    private fun answered(ended: Ended) {
        val day = ended.id.removePrefix("contest.").toLongOrNull() ?: return
        finish(ContestRun(world.meeting(day, Discipline.WORDS), listOf(Contest.points(ended.marks)), ended = ended))
    }

    private fun finish(run: ContestRun) {
        val hero = now.hero ?: return
        val result = world.enter(hero, run.discipline, run.meeting.day, run.sum, now.now)
        become(result, false)
        memory.write(Memory.CONTEST, null)
        state.update { it.copy(screen = Screen.CONTEST, contest = run.copy(news = result.news)) }
        tell()
    }

    // ---- Duels

    /** What the other one says before this round, at the level of the reader. */
    fun stance(run: DuelRun, round: Int = run.state.round, study: Study = now.study): Stance {
        val lean = if (round == run.state.round) run.state.duelists[1 - run.seat].lean else run.rounds.first { it.round == round }.sides[1 - run.seat].lean
        return Stances.say(lean, study.lessons, SeededRandom(run.state.seed * 31 + round * 7919L + run.seat))
    }

    fun duel(rival: Rival) {
        val hero = now.hero ?: return
        if (world.rivals(hero).none { (r, ready) -> r.being == rival.being && ready }) return
        val seed = newSeed()
        state.update { it.copy(screen = Screen.DUEL, duel = DuelRun(Duel.start(seed), rival, world.content.beings.getValue(rival.being).name, "duel.${rival.being}.$seed"), problem = null) }
    }

    /** One move of a duel on this device alone. The other one chooses without knowing it. */
    internal fun strike(move: Choice) {
        val run = now.duel?.takeIf { it.table == null && !it.state.over } ?: return
        val rival = run.rival ?: return
        if (move !in Duel.choices(run.state, run.seat)) return
        val theirs = rival.sparring.move(run.state, 1, SeededRandom(run.state.seed xor run.state.round * 104_729L))
        val round = Duel.resolve(run.state, mapOf(0 to move, 1 to theirs))
        val after = run.copy(state = round.state, rounds = run.rounds + round)
        state.update { it.copy(duel = after) }
        if (round.state.over) pay(after)
    }

    /** Pays for a finished duel, once. */
    internal fun pay(run: DuelRun) {
        val hero = now.hero ?: return
        val result = world.afterDuel(hero, run.rival, run.key, run.state.won(run.seat), now.now)
        if (result.hero == hero) return
        become(result, false)
        state.update { it.copy(duel = it.duel?.copy(news = result.news)) }
    }

    private companion object {
        /** Stands for a try that has begun and has no points yet. */
        const val OPEN = -1
    }
}
