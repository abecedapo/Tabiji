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
            Label("Test version ${platform.version}", style = Type.small, colour = LocalColours.current.quiet)
        }
    }
}

/** Name, look and start. The figure stays in view and changes with every tap. */
@Composable
fun Create(state: GameState, controller: Controller) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val c = LocalColours.current
    val wide = maxWidth >= WideFrom
    var name by rememberSaveable { mutableStateOf(state.name.take(World.NAME)) }
    var skin by rememberSaveable { mutableStateOf("fair") }
    var hair by rememberSaveable { mutableStateOf("short") }
    var hairColour by rememberSaveable { mutableStateOf("umber") }
    var outfit by rememberSaveable { mutableStateOf("woad") }
    var scarf by rememberSaveable { mutableStateOf("madder") }
    var style by rememberSaveable { mutableStateOf(Style.BLADE) }
    var reading by rememberSaveable { mutableStateOf(Reading.NEW) }
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.NORMAL) }
    val look = Look(skin, hair, hairColour, outfit, scarf)
    val content = controller.world.content
    val info = content.styles.first { it.id == style }
    val art = LocalArt.current
    val figure = remember(art, look, style) { art.figure(Appearance(look, mapOf(Slot.WEAPON to info.weapon), style), content) }
    val picture: @Composable (Modifier) -> Unit = { m -> FigurePicture(figure, "Your character", m.clip(Shapes.button).background(c.field).padding(Space.normal)) }
    val form: @Composable () -> Unit = {
        Field(name, { name = it.take(World.NAME) }, "Name of your character", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done))
        Colours("Skin", Looks.skins, skin) { skin = it }
        Names("Hair", Looks.hairs, hair) { hair = it }
        Colours("Hair colour", Looks.hairColours, hairColour) { hairColour = it }
        Colours("Clothes", Looks.outfits, outfit) { outfit = it }
        Colours("Scarf", Looks.scarves, scarf) { scarf = it }
        Heading("How do you fight?")
        Label("This only sets your first weapon and two attributes. You can learn everything later.", style = Type.small, colour = c.quiet)
        content.styles.forEach { s -> Pick(s.name, style == s.id, { style = s.id }, Modifier.fillMaxWidth(), "${s.text} ${s.raises.joinToString(" and ") { it.title }} +1.") }
        Heading("Help with reading")
        Reading.entries.forEach { r -> Pick(r.title, reading == r, { reading = r }, Modifier.fillMaxWidth(), r.note) }
        Label("You know some already? On the Learn page you can take every exam right away and skip the lessons.", style = Type.small, colour = c.quiet)
        Heading("How hard should it be?")
        Difficulty.entries.forEach { d -> Pick(d.title, difficulty == d, { difficulty = d }, Modifier.fillMaxWidth(), d.note) }
        Label("You can change this at any time.", style = Type.small, colour = c.quiet)
        Action("Begin", { controller.create(name, look, style, difficulty, reading) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = name.isNotBlank())
        if (name.isBlank()) Label("Your character needs a name first.", style = Type.small, colour = c.warning)
    }
    if (wide) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 1000.dp)) {
            TopLine("New character", controller::back)
            Row(Modifier.padding(horizontal = Space.wide), Arrangement.spacedBy(Space.section)) {
                picture(Modifier.weight(0.8f).padding(vertical = Space.small).height(440.dp))
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = Space.section), Arrangement.spacedBy(Space.normal)) { form() }
            }
        }
    } else Column(Modifier.fillMaxSize()) {
        TopLine("New character", controller::back)
        picture(Modifier.fillMaxWidth().height(if (this@BoxWithConstraints.maxHeight < 600.dp) 130.dp else 200.dp).padding(horizontal = Space.wide))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Space.wide), Arrangement.spacedBy(Space.normal)) { form() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Colours(title: String, options: List<Pair<String, String>>, chosen: String, onChoose: (String) -> Unit) = Column {
    val art = LocalArt.current
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Label(title, style = Type.strong)
        Label(options.firstOrNull { it.first == chosen }?.second.orEmpty(), colour = LocalColours.current.quiet)
    }
    // One row where it fits, otherwise two equal ones.
    BoxWithConstraints {
        val each = if (maxWidth / options.size >= 44.dp || options.size <= 4) options.size.coerceAtLeast(8) else options.size / 2
        val size = minOf(Sizes.other, maxWidth / each)
        Column { options.chunked(each).forEach { row -> Row { row.forEach { (id, name) -> Swatch(art.material(id), "$title: $name", chosen == id, { onChoose(id) }, size = size) } } } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Names(title: String, options: List<Pair<String, String>>, chosen: String, onChoose: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
    Label(title, style = Type.strong)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        options.forEach { (id, name) -> Pick(name, chosen == id, { onChoose(id) }) }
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
