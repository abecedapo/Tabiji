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
import io.github.abecedapo.tabiji.game.FriendView
import io.github.abecedapo.tabiji.game.PuzzleRun
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.session.CrossingRounds
import kotlin.random.Random
import io.github.abecedapo.tabiji.world.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Draws the computer's screens to desktop/build/screens and checks what only a computer has. */
class DesktopTest {
    private val folder = Files.createTempDirectory("tabiji")

    private fun draw(name: String, state: GameState, dark: Boolean = false, width: Int = 1080, height: Int = 760) {
        val controller = Controller(FileMemory(folder.resolve("draw")), InMemoryServer(), CoroutineScope(Dispatchers.Default), Dispatchers.Default, world) { 7L }
        val scene = ImageComposeScene(width, height, Density(1f)) {
            val art = remember { loadArt() }
            TabijiTheme(GameFont, dark) { TabijiScreens(state, controller, art, Computer()) }
        }
        val file = File("build/screens/$name.png")
        file.parentFile.mkdirs()
        file.writeBytes(scene.render().encodeToData()!!.bytes)
        scene.close()
    }

    private val world = World(Content.load())
    private val noon = Moment(400_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private val steps = world.content.quests.getValue("boar").steps.map { it.id }
    private val marcel = world.create("Marcel", Look("fair", "short", "umber", "woad", "madder"), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
        .let { h ->
            h.copy(
                xp = 260, points = 1, coins = 164, place = "square", known = setOf("square", "forge", "market", "riverbank", "edge", "trail", "clearing"), friend = Bond("duo", "Žan"),
                done = h.done + steps.take(4).map { Done(it, sent = true) } + Done("start.pie", sent = true), words = setOf("ohayou", "hai", "migi", "ue", "mori"),
                bag = mapOf("remedy" to 3, "berries" to 5, "trout.smoked" to 1, "mushroom.lantern" to 2, "shell.pearl" to 1, "hood.green" to 1),
                worn = mapOf(Slot.WEAPON to "sword.militia", Slot.SHIELD to "shield.round", Slot.FEET to "boots.trail", Slot.BODY to "vest.padded"),
            )
        }
    private val zan = Card("Žan", 2, "square", Appearance(Look("tan", "curly", "soot", "pine", "amber"), mapOf(Slot.WEAPON to "bow.yew"), Style.BOW))

    private fun game(hero: Hero = marcel, screen: Screen = Screen.WORLD, now: Moment = noon) =
        GameState(screen = screen, online = true, hero = hero, now = now, friend = FriendView(Letter("duo", zan.copy(place = hero.place), idle = 2), connected = true))

    private val teacher = Teacher(Lessons.load())

    private fun learned(vararg lessons: String): Study = lessons.fold(Study()) { s, l ->
        var now = teacher.startLesson(s, l, true, Random(1))
        while (now.running!!.pages.isNotEmpty()) {
            now = teacher.answer(now, (now.running!!.page as Page.Asked).question.right, 3, game().day - 3, Random(1))
            now = teacher.turn(now, Random(1))
        }
        teacher.finish(now, game().day - 3)!!.first
    }

    private fun heavyRound(seat: Int): GameState {
        val party = listOf(world.card(marcel), zan)
        var fight = Fight.start(3, party.map { it.loadout })
        val results = mutableListOf<RoundResult>()
        while (fight.intent !is Intent.Heavy) {
            val r = Fight.resolve(fight, mapOf(0 to Choice.ATTACK, 1 to Choice.ATTACK))
            results += r
            fight = r.state
        }
        return GameState(
            screen = Screen.FIGHT, online = true, counts = true,
            coop = CoopView(
                SessionInfo("s", "K7RWQ2", 3, 2, seat), true, listOf(Member(0, "Marcel", 0, party[0]), Member(1, "Žan", 0, party[1])),
                fight, fight.round, fight.over, fight.checksum(), results, null, listOf(seat), Trouble.NONE, 24,
            ),
        )
    }

    @Test
    fun `draws every kind of window`() {
        draw("title", GameState(name = "Marcel", online = true))
        draw("create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))
        draw("world", game())
        draw("world-dark", game(marcel.copy(place = "clearing")), dark = true)
        draw("world-large", game(marcel.copy(place = "trail"), now = Moment(noon.millis + Moment.DAY / 2)), width = 1600, height = 900)
        draw("talk", game().let { it.copy(talk = world.begin(it.hero!!, "haru", it.now)) })
        draw("map", game(screen = Screen.MAP))
        draw("journal", game(screen = Screen.JOURNAL))
        draw("bag", game(screen = Screen.BAG))
        draw("shop", game(marcel.copy(place = "market"), Screen.SHOP).copy(shop = "mina"))
        draw("hero", game(screen = Screen.HERO))
        draw("friend", game(screen = Screen.FRIEND))
        draw("learn", game(marcel.copy(friend = null), Screen.LEARN).copy(study = learned("h1", "h2", "h3")))
        draw("chart", game(screen = Screen.CHART).copy(study = learned("h1", "h2", "h3")))
        draw("lesson", game(screen = Screen.LESSON).copy(study = teacher.startLesson(learned("h1"), "h2", true, Random(1))))
        draw("lesson-build", game(screen = Screen.LESSON).copy(study = teacher.startLesson(learned("h1"), "h2", true, Random(1)).let { s -> s.copy(running = s.running!!.copy(pages = s.running!!.pages.filter { it is Page.Asked && it.question.ask == Ask.BUILD })) }))
        draw("puzzle", game(marcel.copy(place = "lake", friend = null), Screen.PUZZLE).copy(study = learned("h1", "h2", "h3"), puzzle = world.content.puzzles.getValue("reeds").second.let { PuzzleRun(it, CrossingRounds(teacher.lessons, it.script).start(5, listOf(world.card(marcel).copy(lessons = listOf("h1", "h2", "h3"))))) }))
        draw("lake", game(marcel.copy(place = "lake", friend = null)))
        draw("school", game(marcel.copy(place = "school", friend = null)))
        draw("fight", heavyRound(0))
        draw("fight-dark", heavyRound(1), dark = true)
        draw("fight-start", GameState(screen = Screen.FIGHT, practice = PracticeFight(Fight.start(5, 1))))
        draw("fight-narrow", heavyRound(0), width = 400, height = 760)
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
        FileMemory(file).write("hero", "a save")
        val again = FileMemory(file)
        assertEquals("a save", again.read("hero"))
        assertNull("another player has their own save", FileMemory(folder.resolve("deep/player-2.properties")).read("hero"))
        assertEquals("Marcel Ručman", again.name)
        assertEquals(Identity("id", "secret"), again.identity)
        assertEquals(Long.MIN_VALUE, again.session!!.seed)
        again.session = null
        assertNull(FileMemory(file).session)
        assertEquals("Marcel Ručman", FileMemory(file).name)
    }
}
