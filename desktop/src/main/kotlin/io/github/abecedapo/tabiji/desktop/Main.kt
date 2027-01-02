package io.github.abecedapo.tabiji.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DelveRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Sound
import io.github.abecedapo.tabiji.game.UpdateState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.CardTable
import io.github.abecedapo.tabiji.game.VoiceState
import io.github.abecedapo.tabiji.anki.AnkiGrade
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.rules.Shot
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.World
import java.awt.Dimension
import java.io.File
import java.security.SecureRandom
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.jetbrains.skia.Image

private val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight)

/** Number keys choose, Escape goes back. */
fun Controller.onKey(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val now = state.value
    if (event.key == Key.Escape && now.canGoBack) {
        back()
        return true
    }
    val number = digits.indexOf(event.key)
    val hero = now.hero
    val talk = now.talk
    if (now.screen == Screen.WORLD && hero != null && talk != null && number >= 0) {
        answer(world.view(hero, talk, now.now).replies.getOrNull(number)?.index ?: return false)
        return true
    }
    val dare = now.dare
    if (now.screen == Screen.DARE && dare != null) {
        val enter = event.key == Key.Enter
        when {
            dare.over -> if (enter) desk.leaveDare() else return false
            dare.verdict != null -> if (enter) desk.nextDare() else return false
            dare.now.question.ask == Ask.TYPE || dare.now.question.ask == Ask.BUILD -> return false
            else -> desk.answerDare(dare.now.question.options.getOrNull(number) ?: return false)
        }
        return true
    }
    val check = now.check
    if (now.screen == Screen.CHECK && check != null) {
        if (check.done) return (event.key == Key.Enter).also { if (it) closeCheck() }
        checked(check.question.options.getOrNull(number) ?: return false)
        return true
    }
    if (now.screen == Screen.LESSON) return onLessonKey(event.key, number)
    if (now.screen == Screen.CARDS && now.cards.running) return onCardKey(now.cards, event.key, number)
    val puzzle = now.puzzle
    if (now.screen == Screen.PUZZLE && puzzle != null) {
        if (number !in puzzle.state.junction.signs.indices || puzzle.state.over || !puzzle.reads) return false
        follow(number)
        return true
    }
    if (now.screen == Screen.FISHING || now.screen == Screen.GATHERING || now.screen == Screen.HAUL) return onFieldKey(event.key, number)
    if (now.screen in listOf(Screen.DIGGING, Screen.TRACKING, Screen.KITCHEN, Screen.KETTLE)) return onHillKey(event.key, number)
    if (now.screen == Screen.CONTEST || now.screen == Screen.DUEL) return onArenaKey(event.key, number)
    if (now.screen == Screen.TAMING) {
        val taming = now.taming?.taming ?: return false
        if (taming.over) return (event.key == Key.Enter).also { if (it) open(Screen.WORLD) }
        home.patience(Patience.entries.getOrNull(number) ?: return false)
        return true
    }
    val delve = now.delve
    if (now.screen == Screen.DELVE && delve != null && (delve.leaving || !delve.entered || delve.state.fight == null)) return onMineKey(delve, event.key, number)
    val fight = now.takeIf { it.screen == Screen.FIGHT || it.screen == Screen.DELVE }?.fight ?: return false
    val enter = event.key == Key.Enter
    when {
        fight.over -> if (enter && now.practice != null) back() else return false
        now.told?.waits == true -> if (enter) goOn() else return false
        now.asking?.teaches == true -> if (enter) understood() else return false
        else -> {
            val question = now.asking?.question ?: return false
            // Tiles are put in order with the mouse, and a word is typed.
            if (question.ask == Ask.BUILD || question.ask == Ask.TYPE) return false
            answer(question.options.getOrNull(number) ?: return false)
        }
    }
    return true
}

/** The chambers of the old mine. The number on a button is the move that it makes. */
private fun Controller.onMineKey(run: DelveRun, key: Key, number: Int): Boolean {
    val s = run.state
    when {
        run.leaving -> return false
        !run.entered -> if (key == Key.Enter) enterDelve() else return false
        s.over -> if (key == Key.Enter) leaveFight() else return false
        else -> {
            val fits = when {
                s.doors.isNotEmpty() -> number in s.doors.indices || number == Delve.LEAVE
                s.lock != null -> run.table == null && number in s.lock!!.stones.indices || s.lock!!.hands == run.seat && number in s.lock!!.stones.indices
                s.here?.chamber == Chamber.VEIN -> number in 0..1
                s.here?.chamber == Chamber.CAMP -> number in 0..1 || number == 2 && s.party.size > 1 || number == Delve.LEAVE
                else -> number in 0..2
            }
            if (!fits) return false
            delve("$number")
        }
    }
    return true
}

/** Contests of the day and duels. */
private fun Controller.onArenaKey(key: Key, number: Int): Boolean {
    val now = state.value
    val enter = key == Key.Enter
    if (now.screen == Screen.DUEL) {
        val run = now.duel ?: return false
        val rival = run.rival
        when {
            run.waiting -> return false
            run.state.over -> if (enter) leaveDuel() else if (number == 0 && rival != null) arena.duel(rival) else return false
            else -> strikeDuel(Duel.MOVES.getOrNull(number)?.takeIf { it in Duel.choices(run.state, run.seat) } ?: return false)
        }
        return true
    }
    val run = now.contest ?: return false
    val stalk = run.stalk
    val line = run.line
    when {
        run.over -> if (enter) back() else return false
        line?.over == true || stalk?.over == true -> if (enter) arena.next() else return false
        line != null -> arena.hand(Hand.entries.getOrNull(number) ?: return false)
        stalk != null -> if (number == Move.SHOOT.ordinal && stalk.chance == Shot.MISSED || number == Move.LOOK.ordinal && !stalk.near) return false else arena.move(Move.entries.getOrNull(number) ?: return false)
        run.discipline == Discipline.FISHING -> if (enter) arena.cast() else return false
        else -> if (number in 0..1) arena.sign(first = number == 0) else return false
    }
    return true
}

/** Digging, tracking, cooking and brewing. */
private fun Controller.onHillKey(key: Key, number: Int): Boolean {
    val now = state.value
    val enter = key == Key.Enter
    when (now.screen) {
        Screen.DIGGING -> {
            val run = now.digging
            when {
                run == null -> field.openDig(now.hero?.let { world.content.place(it.place).veins.getOrNull(number) }?.id ?: return false)
                run.shaft.over -> if (enter) back() else return false
                number == 3 -> field.climb()
                else -> field.stroke(Stroke.entries.getOrNull(number) ?: return false)
            }
        }
        Screen.TRACKING -> {
            val stalk = now.hunt?.stalk
            when {
                stalk == null -> if (number in 0..1) field.sign(first = number == 0) else return false
                stalk.over -> if (enter) open(Screen.WORLD) else return false
                number == Move.SHOOT.ordinal && stalk.chance == Shot.MISSED || number == Move.LOOK.ordinal && !stalk.near -> return false
                else -> field.move(Move.entries.getOrNull(number) ?: return false)
            }
        }
        Screen.KETTLE -> {
            val run = now.kettle
            when {
                run.made != null -> if (enter) open(Screen.WORLD) else return false
                run.brew != null -> field.ladle(Ladle.entries.getOrNull(number) ?: return false)
                else -> return false
            }
        }
        else -> {
            val run = now.kitchen
            when {
                run.made != null -> if (enter) open(Screen.WORLD) else return false
                run.pot != null -> field.fire(listOf(Fire.LESS, Fire.SAME, Fire.MORE).getOrNull(number) ?: return false)
                else -> return false
            }
        }
    }
    return true
}

/** Fishing and gathering with one hand on the keyboard: Enter for the next thing, numbers to choose. */
private fun Controller.onFieldKey(key: Key, number: Int): Boolean {
    val now = state.value
    val enter = key == Key.Enter
    when (now.screen) {
        Screen.FISHING -> {
            val run = now.fishing ?: return false
            when {
                run.question != null -> if (run.verdict != null) { if (enter) field.goOn() else return false } else field.answer(run.question!!.options.getOrNull(number) ?: return false)
                run.landed -> if (number in 0..1) field.land(keep = number == 0) else return false
                run.line != null -> field.hand(Hand.entries.getOrNull(number) ?: return false)
                run.shown != null -> if (enter) field.hook() else if (number == 1 && now.calm) field.wait(run.signal) else return false
                enter -> field.cast()
                else -> return false
            }
        }
        Screen.GATHERING -> {
            val walk = now.gathering?.walk ?: return false
            when {
                walk.over -> if (enter) open(Screen.WORLD) else return false
                walk.at == null -> field.approach(walk.offers.getOrNull(number) ?: return false)
                number !in 0..1 -> return false
                walk.rightFirst != null -> field.tell(first = number == 0)
                else -> field.pick(all = number == 1)
            }
        }
        else -> haul(Hand.entries.getOrNull(number) ?: return false)
    }
    return true
}

/** Enter turns a card over, and the numbers are the four answers of Anki. */
private fun Controller.onCardKey(table: CardTable, key: Key, number: Int): Boolean {
    when {
        table.finished -> if (key == Key.Enter) cards.stop() else return false
        table.card == null -> return false
        !table.open -> if (key == Key.Enter) cards.reveal() else return false
        else -> cards.answer(AnkiGrade.entries.getOrNull(if (key == Key.Enter) AnkiGrade.GOOD.ordinal else number) ?: return false)
    }
    return true
}

/** Numbers answer and Enter goes on. Words are put together with the mouse, and typed answers belong to their field. */
private fun Controller.onLessonKey(key: Key, number: Int): Boolean {
    val quiz = state.value.study.running ?: return false
    val question = (quiz.page as? Page.Asked)?.question
    if (key == Key.Enter && (question == null || quiz.verdict != null)) {
        desk.next()
        return true
    }
    if (question == null || quiz.verdict != null || question.ask == Ask.TYPE || question.ask == Ask.BUILD) return false
    desk.answer(question.options.getOrNull(number) ?: return false)
    return true
}

/** Starts the game once more and ends this one. */
private fun again(): Nothing {
    System.getProperty("jpackage.app-path")?.let { ProcessBuilder(it).start() }
    exitProcess(0)
}

fun main(args: Array<String>) {
    if ("--smoke" in args) smoke()
    if ("--voice-check" in args) voiceCheck()
    args.firstOrNull { it.startsWith("--try-update=") }?.let { tryUpdate(BuildInfo.version, LocalRelease(File(it.substringAfter("=")))) }
    // The same with the newest release on GitHub, no matter which version this is.
    if ("--try-update" in args) tryUpdate("0.0.0", GitHubReleases())
    val profile = args.firstOrNull { it.startsWith("--profile=") }?.substringAfter("=").orEmpty()
    val controller = Controller(
        memory = FileMemory.standard(profile),
        server = BuildInfo.server(),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
        network = Dispatchers.IO.limitedParallelism(1),
        world = World(Content.load()),
        newSeed = { SecureRandom().nextLong() },
    )
    // The second player starts from the same folder, so only the first one looks for new versions.
    val updater = Updater(Updater.folder().takeIf { profile.isEmpty() }, BuildInfo.version, restart = { controller.farewell(); again() })
    updater.tidy()
    updater.keepLooking { controller.state.value.updates }
    val computer = Computer(updater, ComputerSounds()).apply { voice.look() }
    application {
        val icon = remember {
            BitmapPainter(Image.makeFromEncoded(Computer::class.java.getResourceAsStream("/tabiji.png")!!.readBytes()).toComposeImageBitmap())
        }
        Window(
            onCloseRequest = {
                controller.farewell()
                exitApplication()
            },
            title = if (profile.isEmpty()) "Tabiji" else "Tabiji, player $profile",
            state = rememberWindowState(size = DpSize(1080.dp, 760.dp)),
            icon = icon,
            onPreviewKeyEvent = controller::onKey,
        ) {
            // A minimised window asks the server for nothing.
            LaunchedEffect(window) { window.addWindowStateListener { controller.setVisible(it.newState and java.awt.Frame.ICONIFIED == 0) } }
            LaunchedEffect(Unit) { window.minimumSize = Dimension(380, 600) }
            val state by controller.state.collectAsState()
            // Paths need the graphics engine, which starts with the window.
            val art = remember { loadArt() }
            TabijiTheme(GameFont) { TabijiScreens(state, controller, art, computer) }
        }
    }
}

/** Draws one screen without a window and leaves. The build uses it to prove that the package starts. */
/** Updates the game and ends. The checks on a real Windows use it. An end with 2 means that nobody has answered. */
private fun tryUpdate(version: String, releases: Releases): Nothing {
    val result = runCatching { Updater(Updater.folder(), version, releases).bring() }
    println(result)
    exitProcess(when (result.getOrNull()?.state) { UpdateState.READY -> 0; UpdateState.FAILED -> 2; else -> 1 })
}

private fun smoke(): Nothing {
    val scene = ImageComposeScene(1080, 760) {
        val art = remember { loadArt() }
        TabijiTheme(GameFont) {
            TabijiScreens(GameState(name = "Smoke"), Controller(FileMemory.standard("smoke"), null, CoroutineScope(Dispatchers.Default), Dispatchers.Default, World(Content.load())) { 1L }, art, Computer())
        }
    }
    val size = scene.render().encodeToData()!!.size
    val sounds = Sound.entries.count { ComputerSounds.load(it).size > 1000 }
    println("Tabiji ${BuildInfo.version} draws, $size bytes, $sounds sounds, online ${BuildInfo.server() != null}")
    exitProcess(if (size > 10_000 && sounds == Sound.entries.size) 0 else 1)
}

/**
 * Lets the voice helper speak into memory and leaves. Every Windows has an English voice, so the build can prove that the
 * way to the voices works. Whether there is a Japanese one is up to the computer.
 */
private fun voiceCheck(): Nothing {
    val english = ComputerVoice("en-US").apply { look().join(30_000) }
    val bytes = if (english.state.value == VoiceState.READY) english.measure("The road is long") else 0
    val japanese = ComputerVoice().apply { look().join(30_000) }
    println("English voice ${english.state.value}, $bytes bytes of sound. Japanese voice ${japanese.state.value}")
    exitProcess(if (english.state.value != VoiceState.READY) 2 else if (bytes < 10_000) 3 else if (japanese.state.value == VoiceState.LOOKING) 4 else 0)
}
