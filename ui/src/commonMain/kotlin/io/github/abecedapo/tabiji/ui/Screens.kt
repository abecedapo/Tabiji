package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiReport
import io.github.abecedapo.tabiji.anki.AnkiSource
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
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
        Box(
            Modifier.fillMaxSize().background(LocalColours.current.background).windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = if (state.screen == Screen.FIGHT) 1100.dp else 560.dp).fillMaxSize()) {
                when (state.screen) {
                    Screen.HOME -> Home(state, controller, platform)
                    Screen.JOIN -> Join(state, controller)
                    Screen.LOBBY -> Lobby(state, controller, platform)
                    Screen.FIGHT -> state.fightView()?.let { FightScreen(it, platform.showsKeys, controller::choose, controller::home, controller::practise) }
                    Screen.DRAWINGS -> Drawings(controller::home)
                    Screen.ANKI -> Anki(platform, controller::home)
                }
            }
        }
    }
}

@Composable
private fun Page(title: String?, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) Label(title, style = Type.heading)
            content()
        }
        if (onBack != null) Action("Back", onBack, Modifier.padding(16.dp).fillMaxWidth())
    }
}

@Composable
private fun Problem(state: GameState) {
    state.problem?.let { Label(it, style = Type.small, colour = LocalColours.current.error) }
}

@Composable
private fun Home(state: GameState, controller: Controller, platform: Platform) = Page(null, null) {
    val c = LocalColours.current
    Picture("location.lake", "morning", "A house on a lake with mountains behind it", Modifier.fillMaxWidth().aspectRatio(1.8f))
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Label("Tabiji", style = Type.title)
        Label("旅路", Modifier.padding(bottom = 6.dp), Type.japaneseBody, c.quiet)
    }
    Label("Test build. One fight for two players, on phones or computers, to prove that the connection holds.", colour = c.quiet)
    Field(
        value = state.name,
        onChange = controller::rename,
        label = "Your name, visible to your friend",
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
    )
    Problem(state)
    if (state.online) {
        if (state.canContinue) Action("Continue the fight", controller::resume, Modifier.fillMaxWidth(), Emphasis.STRONG)
        Action(
            if (state.busy) "Connecting" else "Invite a friend",
            controller::invite,
            Modifier.fillMaxWidth(),
            if (state.canContinue) Emphasis.NORMAL else Emphasis.STRONG,
            enabled = !state.busy,
        )
        Action("Join with a code", { controller.open(Screen.JOIN) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    } else {
        Label("This build has no server address, so only practice works.", style = Type.small, colour = c.warning)
    }
    Action("Practise alone", controller::practise, Modifier.fillMaxWidth(), note = "Works offline")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Action("Drawings", { controller.open(Screen.DRAWINGS) }, Modifier.weight(1f))
        Action(platform.anki.appName, { controller.open(Screen.ANKI) }, Modifier.weight(1f))
    }
    Label("Version ${platform.version}", style = Type.small, colour = c.quiet)
}

@Composable
private fun Join(state: GameState, controller: Controller) = Page("Join a friend", controller::home) {
    var code by rememberSaveable { mutableStateOf("") }
    val ready = code.length == 6 && !state.busy
    Label("Enter the six characters your friend sees.")
    Field(
        value = code,
        onChange = { typed -> code = typed.uppercase().filter { it.isLetterOrDigit() }.take(6) },
        label = "Code",
        style = Type.code,
        keyboard = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Go,
        ),
        onDone = { if (ready) controller.join(code) },
    )
    Problem(state)
    Action(if (state.busy) "Connecting" else "Join", { controller.join(code) }, Modifier.fillMaxWidth(), Emphasis.STRONG, enabled = ready)
}

@Composable
private fun Lobby(state: GameState, controller: Controller, platform: Platform) = Page("Invite your friend", controller::home) {
    val c = LocalColours.current
    val coop = state.coop ?: return@Page
    Picture("creature.traveller", "indigo", null, Modifier.fillMaxWidth().height(180.dp))
    Panel {
        Label("Your code", style = Type.small, colour = c.quiet)
        Label(coop.info.code, Modifier.fillMaxWidth(), Type.code, c.primary, TextAlign.Center)
    }
    Label("Your friend opens Tabiji, taps Join with a code and enters it. The fight starts by itself.")
    when (coop.trouble) {
        Trouble.RECONNECTING -> Label("No connection. Still trying.", style = Type.small, colour = c.warning)
        Trouble.GONE -> Label("This invitation has expired. Go back and make a new one.", style = Type.small, colour = c.error)
        else -> Label("Waiting for your friend.", style = Type.small, colour = c.quiet)
    }
    Action(platform.shareLabel, { platform.share(coop.info.code) }, Modifier.fillMaxWidth(), Emphasis.STRONG)
    Action("Cancel the invitation", controller::forget, Modifier.fillMaxWidth())
}

private val Shown = listOf(
    Triple("creature.traveller", "Character", 200),
    Triple("portrait.angler", "Portrait", 180),
    Triple("creature.dog", "Animal", 200),
    Triple("creature.koi", "Fish", 200),
    Triple("creature.stoneboar", "Monster", 200),
    Triple("item.katana", "Weapon", 96),
    Triple("item.helmet", "Armour", 96),
    Triple("item.ore", "Resource", 96),
    Triple("item.potion", "Item", 96),
    Triple("location.lake", "Location", 190),
)

@Composable
private fun Drawings(onBack: () -> Unit) = Page("Drawings", onBack) {
    val c = LocalColours.current
    Label("Ten samples for the style of the whole game. Tap Next colours to see one drawing in other palettes.", colour = c.quiet)
    val library = LocalArt.current
    Shown.forEach { (id, kind, size) ->
        val names = library[id].palettes.keys.toList()
        var index by rememberSaveable(id) { mutableIntStateOf(0) }
        Panel {
            Picture(id, names[index], kind, Modifier.fillMaxWidth().height(size.dp))
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(kind, style = Type.strong)
                    Label(names[index].replaceFirstChar { it.uppercase() }, style = Type.small, colour = c.quiet)
                }
                if (names.size > 1) Action("Next colours", { index = (index + 1) % names.size })
            }
        }
    }
}

@Composable
private fun Anki(platform: Platform, onBack: () -> Unit) = Page("${platform.anki.appName} check", onBack) {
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
    Label("This only reads. Your decks and schedule stay as they are.", colour = c.quiet)
    when (access) {
        null -> Label("Looking for ${anki.appName}.")
        AnkiAccess.NOT_FOUND -> {
            Label(anki.howToConnect)
            Action("Check again", { attempt++ }, Modifier.fillMaxWidth())
        }
        AnkiAccess.NEEDS_PERMISSION -> {
            Label("Tabiji needs your permission to read ${anki.appName}.")
            Action("Allow access", { platform.requestAnki { attempt++ } }, Modifier.fillMaxWidth(), Emphasis.STRONG)
        }
        AnkiAccess.READY -> {
            failure?.let { Label(it, colour = c.error) }
            if (failure == null && report == null) Label("Reading your decks.")
            report?.let { AnkiResult(it, anki.appName) }
            Action("Check again", { attempt++ }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AnkiResult(report: AnkiReport, app: String) {
    val c = LocalColours.current
    Panel {
        Label("What this $app offers", style = Type.strong)
        Label("Reviewed today: ${report.reviewedToday ?: "not offered"}")
        Label("History of single cards: ${if (report.cardHistoryOffered) "offered" else "not offered"}")
    }
    Panel {
        Label("Decks", style = Type.strong)
        if (report.decks.isEmpty()) Label("No decks found.")
        report.decks.forEach {
            Row(Modifier.padding(top = 6.dp)) {
                Label(it.name, Modifier.weight(1f))
                Label("${it.due} due, ${it.new} new", style = Type.small, colour = c.quiet)
            }
        }
    }
}
