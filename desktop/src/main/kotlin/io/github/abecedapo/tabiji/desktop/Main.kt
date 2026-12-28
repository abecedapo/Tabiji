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
import io.github.abecedapo.tabiji.rules.Fight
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

private val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five)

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
    val view = now.takeIf { it.screen == Screen.FIGHT }?.fightView() ?: return false
    if (view.myChoice != null) return false
    val choice = Fight.choicesFor(view.fight, view.mySeat).getOrNull(number) ?: return false
    choose(choice)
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
