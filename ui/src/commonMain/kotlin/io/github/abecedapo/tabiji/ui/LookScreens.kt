package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.LookPart
import io.github.abecedapo.tabiji.art.Looks
import io.github.abecedapo.tabiji.art.OwnColour
import io.github.abecedapo.tabiji.art.asOwn
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.art.ownColour
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Slot
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.World
import kotlin.random.Random
import kotlinx.serialization.json.Json

private val LookText = Saver<Look, String>({ Json.encodeToString(Look.serializer(), it) }, { Json.decodeFromString(Look.serializer(), it) })

/** The character on one side, and one page of choices on the other. */
@Composable
private fun Styling(title: String, look: Look, worn: Map<Slot, String>, style: Style, onBack: () -> Unit, onLook: (Look) -> Unit, above: @Composable () -> Unit = {}, below: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val c = LocalColours.current
    val art = LocalArt.current
    val content = LocalContent.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val figure = remember(art, look, worn, style) { art.figure(Appearance(look, worn, style), content) }
    val picture: @Composable (Modifier) -> Unit = { m -> FigurePicture(figure, "Your character", m.clip(Shapes.button).background(c.field).padding(Space.normal)) }
    val dice: @Composable (Modifier) -> Unit = { m -> Action("Surprise me", { onLook(Looks.random(Random.Default)) }, m, icon = Icon.AGAIN) }
    val choices: @Composable () -> Unit = {
        above()
        Tabs(Looks.pages.map { it.first }, page) { page = it }
        Looks.pages[page].second.forEach { part -> if (part.colour) Colours(part, look, onLook) else Drawn(part, look, worn, style, onLook) }
        below()
    }
    if (maxWidth >= WideFrom) Column(Modifier.widthIn(max = 1040.dp)) {
        TopLine(title, onBack)
        Row(Modifier.padding(horizontal = Space.page), Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(0.7f), Arrangement.spacedBy(Space.normal)) {
                picture(Modifier.fillMaxWidth().height(minOf(420.dp, this@BoxWithConstraints.maxHeight * 0.6f)))
                dice(Modifier.fillMaxWidth())
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = Space.section), Arrangement.spacedBy(Space.wide)) { choices() }
        }
    } else Column(Modifier.fillMaxSize()) {
        TopLine(title, onBack)
        picture(Modifier.fillMaxWidth().height(if (this@BoxWithConstraints.maxHeight < 600.dp) 130.dp else 190.dp).padding(horizontal = Space.page))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Space.page), Arrangement.spacedBy(Space.wide)) {
            choices()
            dice(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Named(part: LookPart, look: Look) = Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
    Label(part.title, style = Type.strong)
    Label(part.options.firstOrNull { it.first == part.get(look) }?.second.orEmpty(), colour = LocalColours.current.quiet)
}

/** The colours of the game, and at the end one that can be mixed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Colours(part: LookPart, look: Look, onLook: (Look) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
    val art = LocalArt.current
    val now = part.get(look)
    val own = OwnColour.matches(now)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Label(part.title, style = Type.strong)
        Label(if (own) "Your own, $now" else part.options.firstOrNull { it.first == now }?.second.orEmpty(), colour = LocalColours.current.quiet)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        part.options.forEach { (id, name) -> Swatch(art.material(id), "${part.title}: $name", now == id, { onLook(part.set(look, id)) }) }
        // It begins with the colour that was chosen before.
        if (own) Swatch(art.material(now), "${part.title}: your own colour", true, { })
        else IconAction(Icon.PLUS, "${part.title}: mix your own colour", { onLook(part.set(look, art.material(now).asOwn())) })
    }
    if (own) Mixer(ownColour(now)) { onLook(part.set(look, it.asOwn())) }
}

/** Red, green and blue, and the same as six letters and numbers for somebody who has them from elsewhere. */
@Composable
private fun Mixer(colour: Color, onChange: (Color) -> Unit) = Panel {
    val c = LocalColours.current
    var typed by remember { mutableStateOf<String?>(null) }
    fun set(new: Color) { typed = null; onChange(new) }
    Slider("Red", colour.red, 255, colour.copy(red = 0f), colour.copy(red = 1f)) { set(colour.copy(red = it)) }
    Slider("Green", colour.green, 255, colour.copy(green = 0f), colour.copy(green = 1f)) { set(colour.copy(green = it)) }
    Slider("Blue", colour.blue, 255, colour.copy(blue = 0f), colour.copy(blue = 1f)) { set(colour.copy(blue = it)) }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Box(Modifier.size(Sizes.main).clip(Shapes.field).background(colour).border(1.5.dp, c.line, Shapes.field))
        Field(
            typed ?: colour.asOwn(), { t -> typed = ("#" + t.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }).take(7).also { if (OwnColour.matches(it)) onChange(ownColour(it)) } },
            "As a code", Modifier.weight(1f), Type.strong, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
        )
    }
}

/** Shapes are shown on the head or body that they would change, so nobody has to guess what a name means. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Drawn(part: LookPart, look: Look, worn: Map<Slot, String>, style: Style, onLook: (Look) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    val c = LocalColours.current
    val art = LocalArt.current
    val content = LocalContent.current
    val head = part != Looks.top && part != Looks.neck
    // A hat or armour would hide what is being chosen.
    val bare = remember(worn, head) { worn.filterKeys { if (head) it != Slot.HEAD else it != Slot.BODY && it != Slot.WEAPON && it != Slot.SHIELD } }
    Named(part, look)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        part.options.forEach { (id, name) ->
            val here = part.get(look) == id
            val figure = remember(art, look, id, bare) { art.figure(Appearance(part.set(look, id), bare, style), content) }
            FigurePicture(
                figure, null,
                Modifier.size(if (head) 64.dp else 76.dp).clip(Shapes.field).background(if (here) c.surface else c.field).border(if (here) 2.5.dp else 1.5.dp, if (here) c.primary else c.line, Shapes.field)
                    .selectable(here, role = Role.RadioButton) { onLook(part.set(look, id)) }.semantics { contentDescription = "${part.title}: $name" }.padding(if (head) 0.dp else Space.tiny),
                head = head,
            )
        }
    }
}

/** How the hero looks, at any time and for nothing. */
@Composable
fun RestyleScreen(state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    var look by rememberSaveable(stateSaver = LookText) { mutableStateOf(hero.look) }
    Styling("Your looks", look, hero.worn, hero.style, controller::back, { look = it }) {
        if (hero.worn.keys.any { it == Slot.HEAD || it == Slot.BODY }) Label("Hats and armour cover some of it while you wear them.", style = Type.small, colour = LocalColours.current.quiet)
        Action(if (look == hero.look) "Nothing changed yet" else "Keep this look", { controller.restyle(look) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = look != hero.look)
    }
}

// ---- A new character, one question at a time

private enum class Step(val title: String) { LOOK("Who are you?"), STYLE("How do you fight?"), HELP("How should it be?"), KNOWN("Do you know any Japanese?") }

@Composable
fun Create(state: GameState, controller: Controller) {
    val c = LocalColours.current
    var name by rememberSaveable { mutableStateOf(state.name.take(World.NAME)) }
    var look by rememberSaveable(stateSaver = LookText) { mutableStateOf(Look()) }
    var style by rememberSaveable { mutableStateOf(Style.BLADE) }
    var reading by rememberSaveable { mutableStateOf(Reading.NEW) }
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.NORMAL) }
    var at by rememberSaveable { mutableStateOf(Step.LOOK) }
    val content = controller.world.content
    val back = { if (at == Step.LOOK) controller.back() else at = Step.entries[at.ordinal - 1] }
    fun begin(check: Boolean) = controller.create(name, look, style, difficulty, reading, check)
    if (at == Step.LOOK) return Styling(
        "New character", look, mapOf(Slot.WEAPON to content.styles.first { it.id == style }.weapon), style, back, { look = it },
        above = { Field(name, { name = it.take(World.NAME) }, "Name", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)) },
    ) {
        Action(if (name.isBlank()) "Your character needs a name" else "Go on", { at = Step.STYLE }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = name.isNotBlank())
        Label("You can change your looks at any time.", Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center)
    }
    Page(at.title, back) {
        when (at) {
            Step.LOOK -> Unit
            Step.STYLE -> {
                Label("This only sets your first weapon and two attributes. You can learn everything later.", colour = c.quiet)
                content.styles.forEach { s -> Pick(s.name, style == s.id, { style = s.id }, Modifier.fillMaxWidth(), s.text) }
                Action("Go on", { at = Step.HELP }, Modifier.fillMaxWidth(), Emphasis.MAIN)
            }
            Step.HELP -> {
                Label("Enemies", style = Type.strong)
                Difficulty.entries.forEach { d -> Pick(d.title, difficulty == d, { difficulty = d }, Modifier.fillMaxWidth(), d.note) }
                Label("Latin letters below Japanese words", style = Type.strong)
                Reading.entries.forEach { r -> Pick(r.title, reading == r, { reading = r }, Modifier.fillMaxWidth(), r.note) }
                Action("Go on", { at = Step.KNOWN }, Modifier.fillMaxWidth(), Emphasis.MAIN)
            }
            Step.KNOWN -> {
                Label("Your fights teach you Japanese from the very first sign. If you know some already, a short check finds the place where they should begin.")
                Action("I am new to it", { begin(false) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.LEARN, note = "Begin with the first signs")
                Action("Check what I know", { begin(true) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.SEARCH, note = "10 to 30 questions, and it stops where it gets hard")
                Label("You can also do this later, from the notebook in your journal.", style = Type.small, colour = c.quiet)
            }
        }
    }
}

/** Finds out where the fights should begin to teach. */
@Composable
fun CheckScreen(state: GameState, controller: Controller, keys: Boolean) {
    val check = state.check ?: return
    val c = LocalColours.current
    val lessons = controller.desk.teacher.lessons
    if (check.done) return Page("What you know", null) {
        val known = lessons.chapters.take(check.low)
        val next = lessons.chapters.getOrNull(check.low)
        if (known.isEmpty()) Label("We begin at the very beginning. Your first fight shows you the first signs.", style = Type.heading)
        else {
            Label("You know ${if (known.size == 1) "a whole chapter" else "${known.size} chapters"} already.", style = Type.heading)
            Column(verticalArrangement = Arrangement.spacedBy(Space.small)) { known.forEach { Mark(Icon.CHECK, it.title, colour = c.party, style = Type.strong) } }
        }
        if (next != null && known.isNotEmpty()) Label("Your fights go on with: ${next.title}. What you know comes back now and then, so that it stays.")
        Action("Go on", controller::closeCheck, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
    }
    Column(Modifier.widthIn(max = TextWidth).fillMaxSize()) {
        TopLine("What do you know?", controller::back) { Label("Question ${check.asked + 1}", style = Type.small, colour = c.quiet) }
        val q = check.question
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.page), Arrangement.spacedBy(Space.small, Alignment.CenterVertically)) {
            Prompt(q)
            Options(q, false, keys, true, controller::checked)
            Action("I do not know", { controller.checked(null) }, Modifier.fillMaxWidth())
        }
    }
}
