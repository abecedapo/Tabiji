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
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme
import io.github.abecedapo.tabiji.ui.fightView
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.World
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.security.SecureRandom
import kotlin.system.exitProcess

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
    if (now.screen == Screen.LESSON) return onLessonKey(event.key, number)
    val puzzle = now.puzzle
    if (now.screen == Screen.PUZZLE && puzzle != null) {
        if (number !in puzzle.state.junction.signs.indices || puzzle.state.over || !puzzle.reads) return false
        follow(number)
        return true
    }
    if (now.screen == Screen.FISHING || now.screen == Screen.GATHERING || now.screen == Screen.HAUL) return onFieldKey(event.key, number)
    val view = now.takeIf { it.screen == Screen.FIGHT }?.fightView(world.content) ?: return false
    if (view.myChoice != null) return false
    val choice = Fight.choicesFor(view.fight, view.mySeat).getOrNull(number) ?: return false
    choose(choice)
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

fun main(args: Array<String>) {
    if ("--smoke" in args) smoke()
    val profile = args.firstOrNull { it.startsWith("--profile=") }?.substringAfter("=").orEmpty()
    val controller = Controller(
        memory = FileMemory.standard(profile),
        server = BuildInfo.server(),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
        network = Dispatchers.IO.limitedParallelism(1),
        world = World(Content.load()),
        newSeed = { SecureRandom().nextLong() },
    )
    val computer = Computer()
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
private fun smoke(): Nothing {
    val scene = ImageComposeScene(1080, 760) {
        val art = remember { loadArt() }
        TabijiTheme(GameFont) {
            TabijiScreens(GameState(name = "Smoke"), Controller(FileMemory.standard("smoke"), null, CoroutineScope(Dispatchers.Default), Dispatchers.Default, World(Content.load())) { 1L }, art, Computer())
        }
    }
    val size = scene.render().encodeToData()!!.size
    println("Tabiji ${BuildInfo.version} draws, $size bytes, online ${BuildInfo.server() != null}")
    exitProcess(if (size > 10_000) 0 else 1)
}
