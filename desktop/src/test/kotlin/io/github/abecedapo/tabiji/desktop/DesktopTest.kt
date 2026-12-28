package io.github.abecedapo.tabiji.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.PracticeFight
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Member
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Draws the computer's screens to desktop/build/screens and checks what only a computer has. */
class DesktopTest {
    private val folder = Files.createTempDirectory("tabiji")

    private fun draw(name: String, state: GameState, dark: Boolean = false, width: Int = 1080, height: Int = 760) {
        val controller = Controller(FileMemory(folder.resolve("draw")), InMemoryServer(), CoroutineScope(Dispatchers.Default), Dispatchers.Default) { 7L }
        val scene = ImageComposeScene(width, height, Density(1f)) {
            val art = remember { loadArt() }
            TabijiTheme(GameFont, dark) { TabijiScreens(state, controller, art, Computer()) }
        }
        val file = File("build/screens/$name.png")
        file.parentFile.mkdirs()
        file.writeBytes(scene.render().encodeToData()!!.bytes)
        scene.close()
    }

    private fun heavyRound(seat: Int): GameState {
        var fight = Fight.start(3, 2)
        val results = mutableListOf<RoundResult>()
        while (fight.intent !is Intent.Heavy) {
            val r = Fight.resolve(fight, mapOf(0 to Choice.ATTACK, 1 to Choice.ATTACK))
            results += r
            fight = r.state
        }
        return GameState(
            screen = Screen.FIGHT, online = true,
            coop = CoopView(
                SessionInfo("s", "K7RWQ2", 3, 2, seat), true, listOf(Member(0, "Marcel", 0), Member(1, "Žan", 0)),
                fight, results, null, listOf(seat), Trouble.NONE, 24,
            ),
        )
    }

    @Test
    fun `draws every kind of window`() {
        draw("home", GameState(name = "Marcel", online = true))
        draw("fight", heavyRound(0))
        draw("fight-dark", heavyRound(1), dark = true)
        draw("fight-start", GameState(screen = Screen.FIGHT, practice = PracticeFight(Fight.start(5, 1))))
        draw("fight-narrow", heavyRound(0), width = 400, height = 760)
        draw("fight-large", heavyRound(1), width = 1600, height = 900)
        draw("drawings", GameState(screen = Screen.DRAWINGS))
        draw("anki", GameState(screen = Screen.ANKI))
    }

    @Test
    fun `a player survives a restart`() {
        val file = folder.resolve("deep/player.properties")
        FileMemory(file).apply {
            name = "Marcel Ručman"
            identity = Identity("id", "secret")
            session = SessionInfo("s", "K7RWQ2", Long.MIN_VALUE, 2, 1)
        }
        val again = FileMemory(file)
        assertEquals("Marcel Ručman", again.name)
        assertEquals(Identity("id", "secret"), again.identity)
        assertEquals(Long.MIN_VALUE, again.session!!.seed)
        again.session = null
        assertNull(FileMemory(file).session)
        assertEquals("Marcel Ručman", FileMemory(file).name)
    }
}
