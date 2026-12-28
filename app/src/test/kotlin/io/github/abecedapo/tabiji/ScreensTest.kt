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
        override fun share(code: String) = Unit

        @Composable
        override fun Back(enabled: Boolean, onBack: () -> Unit) = Unit
    }

    private fun show(name: String, state: GameState, dark: Boolean = false) {
        val controller = controller()
        rule.setContent {
            TabijiTheme(GameFont, dark) { TabijiScreens(state, controller, art(), phone) }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun controller() = Controller(FakeMemory("Marcel"), InMemoryServer(), CoroutineScope(Dispatchers.Main), Dispatchers.Main) { 7L }

    /** Plays a sensible shared fight until [stop]. */
    private fun shared(seat: Int, seed: Long = 3, stop: (FightState) -> Boolean): GameState {
        var fight = Fight.start(seed, 2)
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
                members = listOf(Member(0, "Marcel", 0), Member(1, "Žan", 0)),
                fight = fight, results = results, myChoice = null,
                waitingFor = listOf(seat), trouble = Trouble.NONE, autoGuardIn = if (fight.round > 1) 24 else null,
            ),
        )
    }

    private val heavy = { f: FightState -> f.intent is Intent.Heavy }
    private fun wordSeat(): Int = (shared(0, stop = heavy).coop!!.fight.intent as Intent.Heavy).wordSeat

    @Test fun home() = show("home", GameState(name = "Marcel", online = true))
    @Test fun homeDark() = show("home-dark", GameState(name = "Marcel", online = true, canContinue = true), dark = true)
    @Test fun join() = show("join", GameState(screen = Screen.JOIN, online = true, problem = "No fight has this code. Check it with your friend."))
    @Test fun lobby() = show("lobby", shared(0) { true }.copy(screen = Screen.LOBBY))
    @Test fun firstRound() = show("fight-first", shared(0) { true })
    @Test fun heavyWord() = show("fight-word", shared(wordSeat(), stop = heavy))
    @Test fun heavyMeaning() = show("fight-meaning", shared(1 - wordSeat(), stop = heavy))
    @Test fun heavyDark() = show("fight-meaning-dark", shared(1 - wordSeat(), stop = heavy), dark = true)
    @Test fun ending() = show("fight-end", shared(0) { false })
    @Test fun lost() = show("fight-offline", shared(0) { it.round == 5 }.let { s ->
        s.copy(coop = s.coop!!.copy(trouble = Trouble.RECONNECTING, myChoice = Choice.ATTACK, waitingFor = listOf(0, 1)))
    })
    @Test fun drawings() = show("drawings", GameState(screen = Screen.DRAWINGS))
    @Test fun anki() = show("anki", GameState(screen = Screen.ANKI))

    @Test fun lobbyDark() = show("lobby-dark", shared(0) { true }.copy(screen = Screen.LOBBY), dark = true)
    @Test fun explained() = show("fight-help", shared(0) { true }.copy(help = true))
    @Test fun drawingsDark() = show("drawings-dark", GameState(screen = Screen.DRAWINGS), dark = true)

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun ordinarySmallPhone() {
        show("small-word", shared(wordSeat(), stop = heavy))
        for (label in listOf("Left", "Above", "Right", "Break", "Guard", "Only you see it")) rule.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun ordinarySmallPhoneMeaning() = show("small-meaning", shared(1 - wordSeat(), stop = heavy))

    @Test
    @Config(qualifiers = "w411dp-h4300dp-mdpi")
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
    fun `practice can be played with taps`() {
        val controller = controller()
        rule.setContent {
            val state by controller.state.collectAsState()
            TabijiTheme(GameFont) { TabijiScreens(state, controller, art(), phone) }
        }
        rule.onNodeWithText("Practise alone").performScrollTo().performClick()
        rule.onNodeWithText("Round 1 of 10").assertIsDisplayed()
        rule.onNodeWithText("Attack").performClick()
        rule.onNodeWithText("Round 2 of 10").assertIsDisplayed()
        rule.onNodeWithText("Attack").performClick()
        rule.onNodeWithText("Above").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/screens/practice-heavy.png")
    }
}
