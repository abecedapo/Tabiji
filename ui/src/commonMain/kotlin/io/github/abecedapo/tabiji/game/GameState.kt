package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.CrossingState
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Ended
import io.github.abecedapo.tabiji.learn.Challenge
import io.github.abecedapo.tabiji.learn.DareKind
import io.github.abecedapo.tabiji.learn.DareLevel
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teach
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.rules.DelveState
import io.github.abecedapo.tabiji.rules.DelveTurn
import io.github.abecedapo.tabiji.rules.Delver
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.CrossingTable
import io.github.abecedapo.tabiji.session.DelveTable
import io.github.abecedapo.tabiji.session.FightTable
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Letter
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Puzzle
import io.github.abecedapo.tabiji.world.Talking
import java.util.TimeZone

enum class Screen {
    TITLE, CREATE, CLAIM,

    /** The five sections of the game. All of them work without a friend. */
    WORLD, LEARN, JOURNAL, BAG, HERO,

    FRIEND, MAP, SHOP, MORE, POINTS, DEVICE, CHART,
    LESSON, RESULT, PUZZLE, LESSONS, PRACTICE, RESTYLE, CHECK, DARES, DARE,
    FISHING, GATHERING, WORKSHOP, HAUL, BOOK,
    DIGGING, TRACKING, KITCHEN, KETTLE, ORDERS, DELVE,
    HOUSE, MUSEUM, PETS, TAMING,

    /** Everybody else: friends, their pages and houses, messages, trades and parties. */
    FRIENDS, PEOPLE, PERSON, VISIT, CHAT, TRADE, PARTY, ME,

    /** Contests of the day, duels and milestones. All of them work alone. */
    CONTESTS, CONTEST, DUELS, DUEL, FEATS,

    /** What one knows, the book of the road, and the player's own cards. */
    KNOWN, PAGES, CARDS,
    JOIN, LOBBY, FIGHT, DRAWINGS;

    val section: Boolean get() = this in WORLD..HERO
}

/** The player's own calendar day. Reviews and study days follow it, not the hours of the game. */
fun calendarDay(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long = Math.floorDiv(millis + zone.getOffset(millis), 86_400_000L)

/** Time set aside for learning, alone or together. */
data class StudyTimer(val minutes: Int, val endsAt: Long, val shared: Boolean, /** Answers of the day when it began. */ val from: Int)

/** A reading puzzle, alone or with [table] together. */
data class PuzzleRun(val puzzle: Puzzle, val state: CrossingState, val turns: List<CrossingTurn> = emptyList(), val seat: Int = 0, val table: CrossingTable? = null) {
    /** This player sees the signs and chooses. */
    val reads: Boolean get() = state.reader == seat

    /** This player knows the way. Alone, one is both. */
    val guides: Boolean get() = table == null || !reads
}

/** A fight on this device alone. */
data class PracticeFight(val state: FightState, val results: List<RoundResult> = emptyList())

/** The way through the old mine, alone or with [table] together. */
data class DelveRun(val id: String, val state: DelveState, /** Names the run, so that it is paid once. */ val key: String, val turns: List<DelveTurn> = emptyList(), val seat: Int = 0, val table: DelveTable? = null,
    /** The rules of this way were read. */
    val entered: Boolean = true,
    /** The player reached for the way out and has to say whether they mean it. */
    val leaving: Boolean = false,
) {
    val me: Delver get() = state.party[seat]

    /** The rounds of the fight that is going on. */
    val rounds: List<RoundResult> get() = if (state.fight == null) emptyList() else turns.takeLastWhile { it.fight?.state?.over == false }.mapNotNull { it.fight }

    /** Every enemy met on this way, and how often it was beaten. */
    val fought: Map<String, Int> get() = (turns.mapNotNull { it.fight?.state } + listOfNotNull(state.fight)).groupBy { it.breed.id }.mapValues { (_, all) -> all.count { it.outcome == Outcome.WON } }

    /** This player's move of the open turn, if there is one already. */
    val moved: String? get() = table?.myMove
}

/** What this device knows about the friend. */
data class FriendView(
    val letter: Letter? = null,
    val gifts: List<Gift> = emptyList(),
    /** The open invitation. */
    val code: String? = null,
    /** False while the server cannot be reached. */
    val connected: Boolean = false,
)

/** Another device played on. The player decides which save stays. */
data class Conflict(val here: String, val there: String, val revision: Int)

/** A small page over the world. */
enum class Sheet { PLACE, TASKS, WAYS }

/**
 * Finds the chapter where somebody stops knowing the answers. Everything below [low] is known, and [high] is the
 * first chapter that is not. A few questions about the chapter in the middle move one of the two.
 */
data class Check(val low: Int, val high: Int, val at: Int, val questions: List<Question>, val index: Int = 0, val good: Int = 0, val asked: Int = 0) {
    val done: Boolean get() = low >= high
    val question: Question get() = questions[index]
}

/** One of the daily quests while it runs. */
data class DareRun(
    val nth: Int, val kind: DareKind, val level: DareLevel, val questions: List<Challenge>, val at: Int = 0, val slips: Int = 0,
    /** A row to remember is still shown. */
    val shown: Boolean = kind == DareKind.MEMORY,
    /** What was wrong, until it was read. */
    val verdict: Verdict? = null, val late: Boolean = false, val news: List<News> = emptyList(),
) {
    val lost: Boolean get() = slips > level.spare
    val over: Boolean get() = verdict == null && (lost || at >= questions.size)
    val now: Challenge get() = questions[at]
}

data class GameState(
    val screen: Screen = Screen.TITLE,
    val sheet: Sheet? = null,
    val name: String = "",
    val online: Boolean = false,
    val busy: Boolean = false,
    val problem: String? = null,
    /** How loud the sounds are, in percent. */
    val volume: Int = 60,
    /** Whether the game looks for new versions by itself. */
    val updates: Boolean = true,
    /** Something could not be stored on this device yet, usually because it is full. */
    val unsaved: Boolean = false,

    val hero: Hero? = null,
    val now: Moment = Moment(0),
    val talk: Talking? = null,
    val shop: String? = null,
    /** What just happened. [newsId] changes with every new message. */
    val news: List<News> = emptyList(),
    val newsId: Int = 0,
    val friend: FriendView = FriendView(),
    val points: List<RestorePoint?> = listOf(null, null, null),
    val conflict: Conflict? = null,
    val deviceCode: String? = null,

    val study: Study = Study(),
    /** How the last lesson, review or exam ended, and what it brought. */
    val ended: Ended? = null,
    val earned: List<News> = emptyList(),
    val timer: StudyTimer? = null,
    val check: Check? = null,
    val dare: DareRun? = null,
    /** Whether this device can read Japanese aloud. */
    val voice: VoiceState = VoiceState.LOOKING,
    val cards: CardTable = CardTable(),

    /** Where the book or the animals were opened from, so that they lead back there. */
    val before: Screen = Screen.JOURNAL,
    val fishing: FishingRun? = null,
    val gathering: GatherRun? = null,
    val bench: BenchRun = BenchRun(),
    /** Nothing has to be answered in time. */
    val calm: Boolean = false,

    val digging: DigRun? = null,
    val hunt: HuntRun? = null,
    val kitchen: KitchenRun = KitchenRun(),
    val kettle: KettleRun = KettleRun(),
    val taming: TameRun? = null,

    val circle: CircleView = CircleView(),
    val contest: ContestRun? = null,
    val duel: DuelRun? = null,

    val puzzle: PuzzleRun? = null,
    val haul: HaulRun? = null,
    val delve: DelveRun? = null,
    val asking: Asking? = null,
    /** How the last answer in a fight was, until the next one. */
    val told: Told? = null,
    /** What this fight has taught so far, and what became of it. */
    val taught: List<Teach> = emptyList(),
    val gained: List<News> = emptyList(),
    /** The chapter whose final exam this fight is. */
    val exam: String? = null,
    /** Who is fought. */
    val foe: String = "boar",
    val coop: FightTable? = null,
    val practice: PracticeFight? = null,
    /** The fight counts for the hero. Otherwise it is only practice. */
    val counts: Boolean = false,
    /** What the last fight brought. */
    val spoils: List<News> = emptyList(),
    val canContinue: Boolean = false,
    /** Whether the explanations of the fight are open. */
    val help: Boolean = false,
) {
    /** Whatever is played together right now. */
    val table: CoopView<*, *>? get() = coop ?: puzzle?.table ?: haul?.table ?: delve?.table ?: duel?.table
    val day: Long get() = calendarDay(now.millis)

    /** How many rounds of fights were played since the game or this way below began, and the last of them. */
    val rounds: Int get() = practice?.results?.size ?: coop?.results?.size ?: delve?.turns?.count { it.fight != null } ?: 0
    val lastRound: RoundResult? get() = practice?.results?.lastOrNull() ?: coop?.results?.lastOrNull() ?: delve?.turns?.lastOrNull { it.fight != null }?.fight

    /** Names the round of a fight, also where several fights follow each other. */
    val fightTurn: Int? get() = fight?.let { f -> delve?.state?.turn ?: f.round }

    /** The fight that is going on, wherever it is. */
    val fight: FightState? get() = practice?.state ?: coop?.fight ?: delve?.state?.fight

    /** This player has moved, and the others have not. */
    val answered: Boolean get() = coop?.myMove != null || delve?.moved != null
    val fightSeat: Int get() = coop?.info?.seat ?: delve?.seat ?: 0

    /** Whether the back button has somewhere to go. On the world's own page it leaves the app. */
    val canGoBack: Boolean get() = screen != Screen.TITLE && !(screen == Screen.WORLD && talk == null)

    /** The friend stands at the same place and was here a moment ago. */
    val friendHere: Boolean get() = friendAwake && friend.letter?.friend?.place == hero?.place
    val friendAwake: Boolean get() = hero?.friend != null && friend.connected && (friend.letter?.idle ?: Int.MAX_VALUE) < AWAKE

    companion object {
        /** A friend who has not been heard of for this many seconds has put the game away. */
        const val AWAKE = 25
    }
}
