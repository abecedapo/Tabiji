package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiReport
import io.github.abecedapo.tabiji.anki.AnkiSource
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.art.Drawing
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.session.Trouble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What differs between a phone and a computer. */
interface Platform {
    val version: String
    val anki: AnkiSource

    /** Asks for access to Anki. [onAnswer] runs whatever the answer is. */
    fun requestAnki(onAnswer: () -> Unit)

    val shareLabel: String
    fun share(code: String)

    /** Whether to show the number key that chooses each action. */
    val showsKeys: Boolean get() = false

    /** Calls [onBack] for the back gesture on a phone. A computer uses the Escape key instead. */
    @Composable
    fun Back(enabled: Boolean, onBack: () -> Unit)
}

@Composable
fun TabijiScreens(
    state: GameState,
    controller: Controller,
    art: ArtLibrary,
    platform: Platform,
) {
    CompositionLocalProvider(LocalArt provides art) {
        platform.Back(state.screen != Screen.HOME, controller::home)
        // The first screen lets its picture reach behind the status bar.
        val sides = if (state.screen == Screen.HOME) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom) else WindowInsets.safeDrawing
        Box(Modifier.fillMaxSize().background(LocalColours.current.background).windowInsetsPadding(sides), contentAlignment = Alignment.TopCenter) {
            when (state.screen) {
                Screen.HOME -> Home(state, controller, platform)
                Screen.JOIN -> Join(state, controller)
                Screen.LOBBY -> Lobby(state, controller, platform)
                Screen.FIGHT -> state.fightView()?.let {
                    FightScreen(it, FightActions(platform.showsKeys, controller::choose, controller::home, controller::practise, controller::toggleHelp))
                }
                Screen.DRAWINGS -> Drawings(controller::home)
                Screen.ANKI -> Anki(platform, controller::home)
            }
        }
    }
}

/** How wide a column of text and buttons gets on a large screen. */
private val Column = 520.dp

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.widthIn(max = Column).fillMaxSize()) {
        TopLine(title, onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.wide, vertical = Space.small),
            verticalArrangement = Arrangement.spacedBy(Space.normal),
            content = content,
        )
    }

@Composable
private fun Problem(state: GameState) {
    state.problem?.let { Label(it, style = Type.small, colour = LocalColours.current.error) }
}

private val Travellers = { x: Float -> listOf(Actor("hero.swordbearer", x - 66f, 380f, 0.86f, lean = -10f), Actor("hero.ranger", x + 14f, 388f, 0.86f, lean = -10f)) }

@Composable
private fun Home(state: GameState, controller: Controller, platform: Platform) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= 760.dp
    val picture = if (wide) maxHeight * 0.42f else minOf(maxHeight * 0.36f, maxWidth * 0.78f)
    val view = @Composable {
        PlacePicture(
            "riverside", "Riverside: an inn, a windmill and a river", Modifier.fillMaxWidth().height(picture),
            top = if (wide) 40f else 0f, middle = if (wide) null else 590f, dim = LocalColours.current.dark, actors = { Travellers(780f) },
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        view()
        Column(Modifier.widthIn(max = Column).fillMaxWidth().padding(horizontal = Space.wide, vertical = Space.wide), Arrangement.spacedBy(Space.normal)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
                Label("Tabiji", style = Type.title)
                Label("旅路", style = Type.word, colour = LocalColours.current.special)
            }
            Field(
                value = state.name,
                onChange = controller::rename,
                label = "Your name",
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            )
            Problem(state)
            if (state.online) {
                if (state.canContinue) Action("Continue the fight", controller::resume, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.ATTACK)
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
                    Action(
                        if (state.busy) "Connecting" else "Invite a friend", controller::invite, Modifier.weight(1f).fillMaxHeight(),
                        if (state.canContinue) Emphasis.NORMAL else Emphasis.MAIN, enabled = !state.busy,
                    )
                    Action("Join with a code", { controller.open(Screen.JOIN) }, Modifier.weight(1f).fillMaxHeight(), enabled = !state.busy)
                }
            } else {
                Label("Only practice works in this build.", style = Type.small, colour = LocalColours.current.warning)
            }
            Column {
                Entry("Practise alone", Icon.ATTACK, controller::practise)
                Divide()
                Entry("Drawings", Icon.PICTURE, { controller.open(Screen.DRAWINGS) })
                Divide()
                Entry(platform.anki.appName, Icon.CARDS, { controller.open(Screen.ANKI) })
            }
            Label("Test version ${platform.version}", style = Type.small, colour = LocalColours.current.quiet)
        }
    }
}

@Composable
private fun Join(state: GameState, controller: Controller) = Page("Join a friend", controller::home) {
    var code by rememberSaveable { mutableStateOf("") }
    val ready = code.length == 6 && !state.busy
    Field(
        value = code,
        onChange = { typed -> code = typed.uppercase().filter { it.isLetterOrDigit() }.take(6) },
        label = "Code from your friend",
        style = Type.code,
        align = TextAlign.Center,
        keyboard = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Go,
        ),
        onDone = { if (ready) controller.join(code) },
    )
    Problem(state)
    Action(if (state.busy) "Connecting" else "Join", { controller.join(code) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = ready)
}

@Composable
private fun Lobby(state: GameState, controller: Controller, platform: Platform) = Page("Invite a friend", controller::home) {
    val c = LocalColours.current
    val coop = state.coop ?: return@Page
    PlacePicture(
        "greenwood", null, Modifier.fillMaxWidth().height(200.dp).clip(Shapes.button), top = 60f, dim = c.dark,
        actors = { listOf(Actor("hero.swordbearer", it.centre - 110f, 404f, 1.5f, lean = -16f), Actor("campfire", it.centre + 70f, 410f, 1.2f, contact = 0.8f)) },
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Label("Your code", style = Type.small, colour = c.quiet)
        Label(coop.info.code, style = Type.code)
    }
    when (coop.trouble) {
        Trouble.RECONNECTING -> Label("No connection. Still trying.", Modifier.fillMaxWidth(), Type.small, c.warning, TextAlign.Center)
        Trouble.GONE -> Label("This invitation has expired. Make a new one.", Modifier.fillMaxWidth(), Type.small, c.error, TextAlign.Center)
        else -> Label("The fight starts when your friend enters it.", Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center)
    }
    Action(platform.shareLabel, { platform.share(coop.info.code) }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    Action("Cancel the invitation", controller::forget, Modifier.fillMaxWidth())
}

private val Kinds = listOf("creatures" to "Creatures", "people" to "People", "weapons" to "Weapons", "armour" to "Armour", "items" to "Items", "resources" to "Materials", "buildings" to "Buildings", "environment" to "Nature and objects")
private val PlaceNames = mapOf("greenwood" to "Greenwood", "riverside" to "Riverside", "ironhold" to "Ironhold", "sakura" to "Sakura Valley", "ruins" to "Forgotten Ruins")

/** Everything that is drawn so far, at the size of the game. */
@Composable
private fun Drawings(onBack: () -> Unit) = Column(Modifier.widthIn(max = 1100.dp).fillMaxSize()) {
    val c = LocalColours.current
    val library = LocalArt.current
    TopLine("Drawings", onBack) { Label("${library.all.size} so far", style = Type.small, colour = c.quiet) }
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp), Modifier.weight(1f).padding(horizontal = Space.wide),
        horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small),
    ) {
        library.allPlaces.forEach { place ->
            item(place.id, { GridItemSpan(if (maxLineSpan >= 8) maxLineSpan / 2 else maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(180.dp).clip(Shapes.field)) {
                    PlacePicture(place.id, PlaceNames[place.id] ?: place.id, Modifier.fillMaxSize(), top = 40f, dim = c.dark)
                    Label(PlaceNames[place.id] ?: place.id, Modifier.padding(Space.small).clip(Shapes.bar).background(c.background).padding(horizontal = Space.small, vertical = 2.dp), Type.smallStrong)
                }
            }
        }
        Kinds.forEach { (kind, title) ->
            item(kind, { GridItemSpan(maxLineSpan) }) { Label(title, Modifier.padding(top = Space.normal), Type.heading) }
            items(library.all.filter { it.kind == kind }, { it.id }) { Tile(it) }
        }
        item("end", { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.size(Space.wide)) }
    }
}

@Composable
private fun Tile(drawing: Drawing) {
    val c = LocalColours.current
    val versions = listOf<String?>(null) + LocalArt.current.variantsOf(drawing.id)
    var at by rememberSaveable(drawing.id) { mutableIntStateOf(0) }
    val more = versions.size > 1
    Column(Modifier.clip(Shapes.field).clickable(enabled = more, role = Role.Button, onClickLabel = "Next colours") { at = (at + 1) % versions.size }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(96.dp).clip(Shapes.field).background(c.field), Alignment.Center) {
            Picture(drawing.id, drawing.name, Modifier.fillMaxSize().padding(if (drawing.width <= 64) 14.dp else 6.dp), versions[at])
        }
        Label(drawing.name, Modifier.padding(top = Space.tiny), Type.small, align = TextAlign.Center, maxLines = 2)
        if (more) Label("${at + 1} of ${versions.size}", style = Type.small, colour = c.quiet)
    }
}

@Composable
private fun Anki(platform: Platform, onBack: () -> Unit) = Page(platform.anki.appName, onBack) {
    val anki = platform.anki
    val c = LocalColours.current
    var access by remember { mutableStateOf<AnkiAccess?>(null) }
    var report by remember { mutableStateOf<AnkiReport?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failure = null
        try {
            withContext(Dispatchers.IO) {
                val now = anki.access()
                access = now
                if (now == AnkiAccess.READY) report = anki.report()
            }
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            failure = "${anki.appName} did not answer: ${e.message ?: "no reason given"}. Open ${anki.appName} once, then try again."
        }
    }
    Label("Tabiji only reads your decks.", style = Type.small, colour = c.quiet)
    when (access) {
        null -> Label("Looking for ${anki.appName}.")
        AnkiAccess.NOT_FOUND -> {
            Label(anki.howToConnect)
            Action("Check again", { attempt++ }, Modifier.fillMaxWidth())
        }
        AnkiAccess.NEEDS_PERMISSION -> {
            Label("Tabiji needs your permission to read ${anki.appName}.")
            Action("Allow access", { platform.requestAnki { attempt++ } }, Modifier.fillMaxWidth(), Emphasis.MAIN)
        }
        AnkiAccess.READY -> {
            failure?.let { Label(it, colour = c.error) }
            if (failure == null && report == null) Label("Reading your decks.")
            report?.let { AnkiResult(it) }
            Action("Check again", { attempt++ }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AnkiResult(report: AnkiReport) {
    val c = LocalColours.current
    Fact("Reviewed today", report.reviewedToday?.toString() ?: "Not offered")
    Fact("History of single cards", if (report.cardHistoryOffered) "Offered" else "Not offered")
    Label("Decks", Modifier.padding(top = Space.small), Type.heading)
    if (report.decks.isEmpty()) Label("No decks found.", colour = c.quiet)
    report.decks.forEach { Fact(it.name, "${it.due} due, ${it.new} new") }
}

@Composable
private fun Fact(name: String, value: String) = Row(horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
    Label(name, Modifier.weight(1f))
    Label(value, style = Type.small, colour = LocalColours.current.quiet)
}
