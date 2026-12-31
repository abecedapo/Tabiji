package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Looks
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Slot
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.World

private val Travellers = { x: Float -> listOf(Actor("hero.swordbearer", x - 66f, 380f, 0.86f, lean = -10f), Actor("hero.ranger", x + 14f, 388f, 0.86f, lean = -10f)) }

/** The first screen, only seen without a character. */
@Composable
fun Title(state: GameState, controller: Controller, platform: Platform) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= WideFrom
    val picture = if (wide) maxHeight * 0.46f else minOf(maxHeight * 0.40f, maxWidth * 0.84f)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        PlacePicture(
            "riverside", "Riverside: an inn, a windmill and a river", Modifier.fillMaxWidth().height(picture),
            top = if (wide) 40f else 0f, middle = if (wide) null else 590f, dim = LocalColours.current.dark, actors = { Travellers(780f) },
        )
        Column(Modifier.widthIn(max = TextWidth).fillMaxWidth().padding(Space.wide), Arrangement.spacedBy(Space.normal)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
                Label("Tabiji", style = Type.title)
                Label("旅路", style = Type.word, colour = LocalColours.current.special)
            }
            Label("A journey through a world that slowly starts to speak Japanese. Alone, or with a friend whenever you like.", colour = LocalColours.current.quiet)
            Action("Begin the journey", { controller.open(Screen.CREATE) }, Modifier.fillMaxWidth(), Emphasis.MAIN)
            if (state.online) Action("Continue from another device", { controller.open(Screen.CLAIM) }, Modifier.fillMaxWidth())
            Column {
                Entry("Practise a fight", Icon.ATTACK, controller::practise)
                Divide()
                Entry("Drawings", Icon.PICTURE, { controller.open(Screen.DRAWINGS) })
            }
            Label(platform.edition, style = Type.small, colour = LocalColours.current.quiet)
        }
    }
}

/** Takes over a character with a code from the other device. */
@Composable
fun Claim(state: GameState, controller: Controller) = Page("Continue from another device", controller::back) {
    var code by rememberSaveable { mutableStateOf("") }
    var long by rememberSaveable { mutableStateOf("") }
    Label("On the other device, open Hero, then Settings, then Play on another device. It shows a code.")
    CodeField(code, 8, "Code from your other device") { code = it }
    Problem(state)
    Action(if (state.busy) "Connecting" else "Continue here", { controller.claim(code) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = code.length == 8 && !state.busy)
    Heading("The other device is gone")
    Label("Then use the long code that you once made on your own page and wrote down.")
    Field(
        long.chunked(5).joinToString(" "), { typed -> long = typed.uppercase().filter { it.isLetterOrDigit() }.take(LONG) }, "Long code, $LONG letters and numbers", style = Type.strong, align = TextAlign.Center,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
    )
    Action(if (state.busy) "Connecting" else "Bring my character back", { controller.recover(long) }, Modifier.fillMaxWidth(), enabled = long.length == LONG && !state.busy)
}

private const val LONG = 20

/** Two devices played on at the same time. Nothing is overwritten without a question. */
@Composable
fun ConflictScreen(state: GameState, controller: Controller) = Page("Two different saves", null) {
    val conflict = state.conflict ?: return@Page
    Label("Your character was played on two devices without a connection. Choose the one that stays. The other one is gone after that.")
    Panel {
        Label("This device", style = Type.strong)
        Label(conflict.here)
        Action("Keep this one", { controller.solve(mine = true) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    Panel {
        Label("The other device", style = Type.strong)
        Label(conflict.there)
        Action("Keep that one", { controller.solve(mine = false) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    Problem(state)
}
