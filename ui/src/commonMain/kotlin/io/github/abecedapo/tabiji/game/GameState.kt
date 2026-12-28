package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Letter
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Talking

enum class Screen {
    TITLE, CREATE, CLAIM,

    /** The five sections of the game. */
    WORLD, JOURNAL, BAG, HERO, FRIEND,

    MAP, SHOP, MORE, POINTS, DEVICE,
    JOIN, LOBBY, FIGHT, DRAWINGS, ANKI;

    val section: Boolean get() = this in WORLD..FRIEND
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

    val coop: CoopView? = null,
    val practice: PracticeFight? = null,
    /** The fight counts for the hero. Otherwise it is only practice. */
    val counts: Boolean = false,
    /** What the last fight brought. */
    val spoils: List<News> = emptyList(),
    val canContinue: Boolean = false,
    /** Whether the fight explains itself. */
    val help: Boolean = false,
) {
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
