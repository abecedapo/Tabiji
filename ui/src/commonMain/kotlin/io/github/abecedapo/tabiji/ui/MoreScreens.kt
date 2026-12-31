package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.Sound
import io.github.abecedapo.tabiji.game.UpdateState
import io.github.abecedapo.tabiji.game.Updates
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Reading
import kotlin.math.roundToInt

/** Everything that can be set, in four short pages. */
@Composable
fun More(state: GameState, controller: Controller, platform: Platform) = Page("Settings", controller::back) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    Tabs(listOf("Game", "Learning", "Save", "More"), page) { page = it }
    when (page) {
        0 -> {
            Label("How hard the enemies hit", style = Type.strong)
            Difficulty.entries.forEach { d -> Pick(d.title, hero.difficulty == d, { controller.difficulty(d) }, Modifier.fillMaxWidth(), d.note) }
            Label("Sounds", style = Type.strong)
            val play = LocalPlay.current
            Slider("Volume", state.volume / 100f, 100, c.line, c.primary) { controller.volume((it * 100).roundToInt()) }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action(if (state.volume == 0) "Turn on" else "Turn off", { controller.volume(if (state.volume == 0) 60 else 0) }, Modifier.weight(1f))
                Action("Try it", { play(Sound.WIN) }, Modifier.weight(1f), enabled = state.volume > 0, icon = Icon.SOUND)
            }
            Entry("Change your looks", Icon.HERO, { controller.open(Screen.RESTYLE) })
        }
        1 -> {
            Label("Latin letters below Japanese words", style = Type.strong)
            Reading.entries.forEach { r -> Pick(r.title, hero.reading == r, { controller.help(r) }, Modifier.fillMaxWidth(), r.note) }
            Label("Time for an answer", style = Type.strong)
            Pick("Against the clock", !state.calm, { controller.field.calm(false) }, Modifier.fillMaxWidth(), "Read in time to block a blow, and pull when a fish bites")
            Pick("As long as I need", state.calm, { controller.field.calm(true) }, Modifier.fillMaxWidth(), "No clock anywhere. Only a final exam keeps one, with twice the time")
            LearnSettings(state, controller)
        }
        2 -> {
            Label("Everything is saved by itself after each action" + if (state.online) ", and copied to the server when there is a connection." else ".", colour = c.quiet)
            Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                Entry("Restore points", Icon.SAVE, { controller.open(Screen.POINTS) })
                if (state.online) Entry("Play on another device", Icon.DEVICE, { controller.open(Screen.DEVICE) })
            }
            StartAgain(state, controller)
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                if (state.online || hero.friend != null) {
                    Entry("Friends", Icon.TWO, { controller.open(Screen.FRIENDS) }, note = state.circle.friends.size.let { if (it == 0) "Optional. The whole journey works alone" else if (it == 1) "One friend" else "$it friends" })
                    Entry("Your page and who sees it", Icon.HERO, { controller.open(Screen.ME) })
                }
                if (state.online) Entry("Practise with a code", Icon.TWO, { controller.open(Screen.JOIN) }, note = "One fight with anyone who has the code")
                Entry(platform.anki.appName, Icon.CARDS, { controller.open(Screen.CARDS) })
                Entry("Drawings", Icon.PICTURE, { controller.open(Screen.DRAWINGS) })
            }
            platform.updates?.let { Versions(it, state, controller) }
            MadeWith()
            Label(platform.edition, style = Type.small, colour = c.quiet)
        }
    }
}

@Composable
private fun Versions(updates: Updates, state: GameState, controller: Controller) {
    val now by updates.state.collectAsState()
    if (now.state == UpdateState.UNAVAILABLE) return
    val c = LocalColours.current
    Panel {
        Label("New versions", style = Type.strong)
        Label(
            when (now.state) {
                UpdateState.LOOKING -> "Looking on GitHub"
                UpdateState.LOADING -> "Version ${now.version} is on its way"
                UpdateState.CURRENT -> "You have the newest one."
                UpdateState.READY -> "Version ${now.version} is ready, and begins with the next start."
                UpdateState.BY_HAND -> "Version ${now.version} is out. This time you have to download it yourself, from the releases of abecedapo/Tabiji on GitHub."
                UpdateState.FAILED -> "That did not work. The game goes on with the version you have."
                else -> "The game can look on GitHub for a new version when it starts."
            }, colour = c.quiet,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Pick("By itself", state.updates, { controller.updates(true) }, Modifier.weight(1f))
            Pick("Only when I ask", !state.updates, { controller.updates(false) }, Modifier.weight(1f))
        }
        if (now.state == UpdateState.READY) Action("Restart now", updates::restartNow, Modifier.fillMaxWidth(), Emphasis.MAIN)
        else if (now.state != UpdateState.LOOKING && now.state != UpdateState.LOADING) Action("Look now", updates::look, Modifier.fillMaxWidth(), icon = Icon.SEARCH)
    }
}

/** Fonts and libraries of others, as their licences ask for it. The full texts are in the folder "licenses" of the app. */
@Composable
private fun MadeWith() {
    var open by rememberSaveable { mutableStateOf(false) }
    if (!open) return Action("What the game is made with", { open = true }, Modifier.fillMaxWidth())
    Panel {
        Label("Drawings, texts and lessons were made for this game.", style = Type.small)
        Label("The font is M PLUS Rounded 1c, under the SIL Open Font License 1.1.", style = Type.small)
        Label("The program uses Kotlin, its libraries and Compose Multiplatform by JetBrains, AndroidX by The Android Open Source Project, and JSpecify, all under the Apache License 2.0. The version for computers also brings Skia and OpenJDK.", style = Type.small)
        Label("Anki and AnkiDroid are programs of their own and not part of the game.", style = Type.small)
        Action("Close", { open = false })
    }
}

@Composable
private fun StartAgain(state: GameState, controller: Controller) {
    var asking by remember { mutableStateOf(false) }
    if (!asking) return Action("Start again with a new character", { asking = true }, Modifier.padding(top = Space.section).fillMaxWidth())
    Panel(Modifier.padding(top = Space.section), special = true) {
        Label("${state.hero?.name} and everything they have will be gone from this device" + (state.hero?.friend?.let { ", and you stop travelling with ${it.name}." } ?: "."))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Action("Keep playing", { asking = false }, Modifier.weight(1f), Emphasis.MAIN)
            Action("Start again", controller::startAgain, Modifier.weight(1f))
        }
    }
}

/** Three saves by hand. */
@Composable
fun Points(state: GameState, controller: Controller) = Page("Restore points", controller::back) {
    val c = LocalColours.current
    var asking by remember { mutableIntStateOf(-1) }
    Label("Keep a moment, and come back to it later. You cannot go back past a gift, because it would exist twice.", colour = c.quiet)
    state.points.forEachIndexed { i, point ->
        Panel {
            Label("Place ${i + 1}", style = Type.small, colour = c.quiet)
            Label(point?.label ?: "Empty", style = Type.strong)
            if (point != null) Label(since(state.now.millis - point.at), style = Type.small, colour = c.quiet)
            val allowed = point != null && state.hero?.let { controller.canRestore(point, it) } == true
            if (asking == i) {
                Label("Go back to this moment? Everything after it is lost.")
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    Action("Stay here", { asking = -1 }, Modifier.weight(1f))
                    Action("Go back", { controller.restore(i); asking = -1 }, Modifier.weight(1f), Emphasis.MAIN)
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action(if (point == null) "Save here" else "Save over it", { controller.savePoint(i) }, Modifier.weight(1f), icon = Icon.SAVE)
                if (point != null) Action("Go back", { asking = i }, Modifier.weight(1f), enabled = allowed)
            }
            if (point != null && !allowed) Label("You have exchanged gifts since then.", style = Type.small, colour = c.warning)
        }
    }
}

private fun since(millis: Long): String = (millis / 60_000).let { m ->
    when {
        m < 2 -> "Just now"
        m < 60 -> "$m minutes ago"
        m < 120 -> "An hour ago"
        m < 2880 -> "${m / 60} hours ago"
        else -> "${m / 1440} days ago"
    }
}

/** The code that brings this character to a second device. */
@Composable
fun DeviceCode(state: GameState, controller: Controller) = Page("Play on another device", controller::back) {
    val c = LocalColours.current
    Label("Play the same character on your phone and your computer. Install Tabiji there, choose Continue from another device, and enter this code.")
    state.deviceCode?.let {
        Panel(special = true) {
            Label(it, Modifier.fillMaxWidth(), Type.code, align = TextAlign.Center)
            Label("It works once and for ten minutes. Keep it to yourself: whoever has it can play as you.", style = Type.small, colour = c.quiet)
        }
    }
    Problem(state)
    Action(if (state.busy) "Connecting" else if (state.deviceCode == null) "Show a code" else "Show a new code", controller::inviteDevice, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy)
    Label("Close the game on one device before you go on with the other. If both play on without a connection, Tabiji asks which one to keep.", style = Type.small, colour = c.quiet)
}
