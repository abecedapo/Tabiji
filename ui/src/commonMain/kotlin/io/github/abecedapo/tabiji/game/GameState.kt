package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.CrossingState
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Ended
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.CrossingTable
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
    LESSON, RESULT, PUZZLE,
    FISHING, GATHERING, WORKSHOP, HAUL, BOOK,
    JOIN, LOBBY, FIGHT, DRAWINGS, ANKI;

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

data class GameState(
    val screen: Screen = Screen.TITLE,
    val name: String = "",
    val online: Boolean = false,
    val busy: Boolean = false,
    val problem: String? = null,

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

    /** Where the book was opened from, so that it leads back there. */
    val before: Screen = Screen.JOURNAL,
    val fishing: FishingRun? = null,
    val gathering: GatherRun? = null,
    val bench: BenchRun = BenchRun(),
    /** Nothing has to be answered in time. */
    val calm: Boolean = false,

    val puzzle: PuzzleRun? = null,
    val haul: HaulRun? = null,
    /** Who is fought. Practice is always with the boar. */
    val foe: String = "boar",
    val coop: FightTable? = null,
    val practice: PracticeFight? = null,
    /** The fight counts for the hero. Otherwise it is only practice. */
    val counts: Boolean = false,
    /** What the last fight brought. */
    val spoils: List<News> = emptyList(),
    val canContinue: Boolean = false,
    /** Whether the fight explains itself. */
    val help: Boolean = false,
) {
    /** Whatever is played together right now. */
    val table: CoopView<*, *>? get() = coop ?: puzzle?.table ?: haul?.table
    val day: Long get() = calendarDay(now.millis)

    val fightRound: Int? get() = practice?.state?.round ?: coop?.fight?.round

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
