package io.github.abecedapo.tabiji

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.abecedapo.tabiji.anki.AnkiDroid
import io.github.abecedapo.tabiji.ui.Platform
import androidx.compose.runtime.Composable
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Member
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme
import io.github.abecedapo.tabiji.ui.japanese
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.abecedapo.tabiji.game.Conflict
import io.github.abecedapo.tabiji.game.FriendView
import io.github.abecedapo.tabiji.game.RestorePoint
import io.github.abecedapo.tabiji.world.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen to app/build/screens. Look at them before a release. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun art() = ArtLibrary.parse(rule.activity.assets.open("art.json").use { it.readBytes().decodeToString() })

    private val phone = object : Platform {
        override val version = "test"
        override val anki by lazy { AnkiDroid(rule.activity) }
        override val shareLabel = "Send the code"
        override fun requestAnki(onAnswer: () -> Unit) = onAnswer()
        override fun share(code: String, fight: Boolean) = Unit

        @Composable
        override fun Back(enabled: Boolean, onBack: () -> Unit) = Unit
    }

    private val world = World(Content.load())
    private val noon = Moment(400_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private val night = Moment(400_000L * Moment.DAY + Moment.DAY * 3 / 4 + 1)

    private fun show(name: String, state: GameState, dark: Boolean = false, then: () -> Unit = {}) {
        val controller = controller()
        rule.setContent {
            TabijiTheme(GameFont, dark) { TabijiScreens(state, controller, art(), phone) }
        }
        rule.waitForIdle()
        then()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun controller() = Controller(FakeMemory("Marcel"), InMemoryServer(), CoroutineScope(Dispatchers.Main), Dispatchers.Main, world) { 7L }

    // ---- States of a game, made with the rules of the world

    private val fresh = world.create("Marcel", Look("fair", "short", "umber", "woad", "madder"), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
    private val zan = world.create("Žan", Look("tan", "curly", "soot", "pine", "amber"), Style.BOW, Difficulty.NORMAL, Reading.KANA).hero.copy(xp = 150, place = "clearing")
    private val steps = world.content.quests.getValue("boar").steps.map { it.id }

    /** The hero after the first [n] steps of the story, with some things in the bag. */
    private fun later(n: Int, place: String) = fresh.copy(
        place = place, xp = 260, points = 1, coins = 64, known = setOf("square", "forge", "market", "riverbank", "edge", "trail", "clearing"),
        done = fresh.done + steps.take(n).mapIndexed { i, s -> Done(s, if (i % 3 == 2) "Žan" else null, true) } + Done("start.pie", sent = true) + Done("start.parcel", sent = true),
        bag = mapOf("remedy" to 3, "berries" to 5, "trout.smoked" to 1, "mushroom.lantern" to 2, "shell.pearl" to 1, "hood.green" to 1, "gloves.work" to 1, "shield.round" to 1, "parcel" to 1, "charm.broken" to 1),
        worn = mapOf(Slot.WEAPON to "sword.worn", Slot.FEET to "boots.trail", Slot.BODY to "vest.padded"),
        words = setOf("hajimemashite", "hai", "ohayou", "konnichiwa", "konbanwa", "hidari", "migi", "ue", "mori", "kawa"),
    )

    private fun paired(hero: Hero) = hero.copy(friend = Bond("duo", "Žan"))
    private fun game(hero: Hero, screen: Screen = Screen.WORLD, now: Moment = noon) = GameState(screen = screen, name = hero.name, online = true, hero = hero, now = now, friend = FriendView(connected = true))
    private fun together(hero: Hero, friendAt: String, screen: Screen = Screen.WORLD, now: Moment = noon, call: String? = null, votes: List<FriendVote> = emptyList(), gifts: List<Gift> = emptyList()) =
        game(paired(hero), screen, now).copy(friend = FriendView(Letter("duo", world.card(zan.copy(place = friendAt)), votes = votes, idle = 3, callsTo = call), gifts, connected = true))

    private fun talk(state: GameState, being: String, id: String? = null) = state.copy(talk = id?.let { Talking(being, it) } ?: world.begin(state.hero!!, being, state.now))

    /** Plays a sensible shared fight until [stop]. */
    private fun shared(seat: Int, seed: Long = 3, stop: (FightState) -> Boolean): GameState {
        val party = listOf(world.card(later(4, "clearing")), world.card(zan))
        var fight = Fight.start(seed, party.map { it.loadout })
        val results = mutableListOf<RoundResult>()
        while (!fight.over && !stop(fight)) {
            val intent = fight.intent
            val pick = fight.activeSeats.associateWith { s ->
                when {
                    intent is Intent.Heavy -> Choice.entries.first { it.braces == intent.direction }
                    intent == Intent.Harden -> Choice.BREAK
                    fight.fighters[s].hp < 25 -> Choice.POTION
                    else -> Choice.ATTACK
                }
            }
            val r = Fight.resolve(fight, pick)
            results += r
            fight = r.state
        }
        return GameState(
            screen = Screen.FIGHT, name = "Marcel", online = true,
            coop = CoopView(
                info = SessionInfo("s", "K7RWQ2", seed, 2, seat), playing = true,
                members = listOf(Member(0, "Marcel", 0, party[0]), Member(1, "Žan", 0, party[1])),
                fight = fight, results = results, myChoice = null,
                waitingFor = listOf(seat), trouble = Trouble.NONE, autoGuardIn = if (fight.round > 1) 24 else null,
            ),
        )
    }

    private val heavy = { f: FightState -> f.intent is Intent.Heavy }
    private fun wordSeat(): Int = (shared(0, stop = heavy).coop!!.fight.intent as Intent.Heavy).wordSeat

    @Test fun title() = show("title", GameState(name = "Marcel", online = true))
    @Test fun titleDark() = show("title-dark", GameState(name = "Marcel", online = true), dark = true)
    @Test fun create() = show("create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))
    @Test fun createLook() = show("create-look", GameState(screen = Screen.CREATE, name = "Marcel", online = true)) {
        rule.onNodeWithText("Long").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Hair colour: Red").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Clothes: Green").performScrollTo().performClick()
        rule.onNodeWithText("Staff").performScrollTo().performClick()
    }
    @Test fun square() = show("world-square", game(fresh))
    @Test fun squareFriend() = show("world-friend", together(later(2, "square"), "square"))
    @Test fun squareDark() = show("world-dark", together(later(2, "square"), "square"), dark = true)
    @Test fun forge() = show("world-forge", game(later(1, "forge")))
    @Test fun market() = show("world-market", game(later(2, "market"), now = Moment(noon.millis + Moment.DAY / 4)))
    @Test fun river() = show("world-river", game(later(2, "riverbank")))
    @Test fun edge() = show("world-edge", game(later(2, "edge")))
    @Test fun trailNight() = show("world-trail-night", game(later(3, "trail"), now = night))
    @Test fun clearing() = show("world-clearing", together(later(4, "clearing"), "clearing"))
    @Test fun hollow() = show("world-hollow", game(later(9, "hollow"), now = night))
    @Test fun called() = show("world-called", together(later(4, "market"), "clearing", call = "boar"))
    @Test fun talkFirst() = show("talk-first", talk(game(fresh), "haru"))
    @Test fun talkCalls() = show("talk-calls", talk(game(later(2, "edge").copy(reading = Reading.KANA)), "gen", "gen.calls")) { rule.onAllNodesWithText("みぎ")[0].performScrollTo().performClick() }
    @Test fun talkGreeting() = show("talk-greeting", talk(game(later(9, "square")).copy(now = night), "haru", "haru.greet"), dark = true)
    @Test fun decideAlone() = show("decide-alone", game(later(7, "square")))
    @Test fun decideTogether() = show("decide-together", together(later(7, "square").let { it.copy(votes = mapOf("boar.choice" to Vote("promise", 0, true))) }, "forge", votes = listOf(FriendVote("boar.choice", "clasp"))))
    @Test fun map() = show("map", together(later(4, "square"), "clearing", Screen.MAP))
    @Test fun journal() = show("journal", together(later(5, "clearing"), "clearing", Screen.JOURNAL))
    @Test fun bag() = show("bag", together(later(4, "square"), "square", Screen.BAG)) { rule.onNodeWithText("Green hood").performClick() }
    @Test fun bagFull() = show("bag-all", game(later(4, "square"), Screen.BAG))
    @Test fun give() = show("bag-give", together(later(4, "square"), "square", Screen.BAG)) {
        rule.onNodeWithText("Red berries").performClick()
        rule.onNodeWithText("Give to Žan").performScrollTo().performClick()
    }
    @Test fun shop() = show("shop", game(later(2, "market"), Screen.SHOP).copy(shop = "mina")) { rule.onNodeWithText("Padded vest").performClick() }
    @Test fun hero() = show("hero", game(later(4, "square"), Screen.HERO))
    @Test fun friendNone() = show("friend-none", game(fresh, Screen.FRIEND))
    @Test fun friendCode() = show("friend-code", game(fresh, Screen.FRIEND).let { it.copy(friend = it.friend.copy(code = "K7RWQ2")) })
    @Test fun friendHere() = show("friend", together(later(5, "square"), "clearing", Screen.FRIEND, gifts = listOf(Gift("a", "remedy", 2, "za boj", mine = false, taken = false), Gift("b", "berries", 4, "", mine = true, taken = true))))
    @Test fun more() = show("more", game(fresh, Screen.MORE))
    @Test fun points() = show("points", game(fresh, Screen.POINTS).copy(points = listOf(RestorePoint("Level 1, Village square", noon.millis - 300_000, Saves.write(fresh)), null, null)))
    @Test fun device() = show("device", game(fresh, Screen.DEVICE).copy(deviceCode = "K7RWQ2XB"))
    @Test fun conflict() = show("conflict", game(fresh).copy(conflict = Conflict("Marcel, level 3, 6 quest steps, Clearing", "Marcel, level 2, 4 quest steps, Forge", 4)))
    @Test fun news() = show("news", game(later(2, "edge")).copy(newsId = 1, news = listOf(News.Got("berries", 2), News.Learned("mori"), News.Stepped("boar.words", "Žan"), News.Level(3))))

    @Test fun lobby() = show("lobby", shared(0) { true }.copy(screen = Screen.LOBBY, hero = paired(later(4, "clearing")), counts = true))
    @Test fun join() = show("join", GameState(screen = Screen.JOIN, online = true, hero = fresh, problem = "Nothing has this code. Check it, or ask for a new one."))
    @Test fun firstRound() = show("fight-first", shared(0) { true })
    @Test fun heavyWord() = show("fight-word", shared(wordSeat(), stop = heavy))
    @Test fun heavyMeaning() = show("fight-meaning", shared(1 - wordSeat(), stop = heavy))
    @Test fun heavyDark() = show("fight-meaning-dark", shared(1 - wordSeat(), stop = heavy), dark = true)
    @Test fun ending() = show("fight-end", shared(0) { false }.copy(counts = true, spoils = listOf(News.Experience(60), News.Got("shard.boarstone", 1), News.Stepped("boar.fight", null))))
    @Test fun explained() = show("fight-help", shared(0) { true }.copy(help = true))
    @Test fun drawings() = show("drawings", GameState(screen = Screen.DRAWINGS))
    @Test fun anki() = show("anki", GameState(screen = Screen.ANKI))

    @Test
    @Config(qualifiers = "w411dp-h2600dp-xhdpi")
    fun heroAll() = show("long-hero", game(later(4, "square"), Screen.HERO))

    @Test
    @Config(qualifiers = "w411dp-h2300dp-xhdpi")
    fun createAll() = show("long-create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallWorld() = show("small-world", together(later(4, "clearing"), "clearing"))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallTalk() = show("small-talk", talk(game(later(6, "square")), "haru", "haru.advice2"))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallCreate() = show("small-create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowTalk() {
        show("narrow-talk", talk(game(fresh), "haru"))
        rule.onNodeWithText("Nice to meet you, Haru.").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowMap() = show("narrow-map", together(later(4, "square"), "clearing", Screen.MAP))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeWorld() {
        show("large-world", together(later(4, "clearing"), "clearing"))
        rule.onNodeWithText("Fight together").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeBag() = show("large-bag", together(later(4, "square"), "square", Screen.BAG)) { rule.onNodeWithText("Green hood").performClick() }

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingWorld() = show("lying-world", talk(together(later(4, "square"), "square"), "haru"))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun ordinarySmallPhone() {
        show("small-word", shared(wordSeat(), stop = heavy))
        for (label in listOf("Left", "Above", "Right", "Break", "Guard", "Only you see it")) rule.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h5200dp-mdpi")
    fun allDrawings() = show("drawings-all", GameState(screen = Screen.DRAWINGS))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingPhone() = show("lying-word", shared(wordSeat(), stop = heavy))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun veryLargeText() {
        show("large-text", shared(wordSeat(), stop = heavy))
        rule.onNodeWithText("Guard").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallPhoneLargeText() {
        val state = shared(wordSeat(), stop = heavy)
        show("small-heavy", state)
        val word = (state.coop!!.fight.intent as Intent.Heavy).direction.japanese
        rule.onNodeWithText(word).assertIsDisplayed()
    }

    @Test
    fun `a new player can start with taps alone`() {
        val controller = controller()
        rule.setContent {
            val state by controller.state.collectAsState()
            TabijiTheme(GameFont) { TabijiScreens(state, controller, art(), phone) }
        }
        fun tap(text: String) = rule.onNodeWithText(text).performScrollTo().performClick()
        tap("Begin the journey")
        tap("Bow")
        tap("Begin")
        rule.onNodeWithText("Village square").assertIsDisplayed()
        tap("Haru")
        tap("Nice to meet you, Haru.")
        tap("What do you need?")
        tap("I will have a look.")
        tap("I will remember.")
        rule.onNodeWithText("Get ready at Tetsu's forge").assertIsDisplayed()
        tap("Forge")
        rule.onNodeWithText("Bag").performClick()
        tap("Red remedy")
        rule.onNodeWithText("Drink it in a fight to recover health.").assertExists()
        rule.onNodeWithText("Hero").performClick()
        rule.onNodeWithText("Level 1").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/screens/tapped.png")
    }
}
