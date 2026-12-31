package io.github.abecedapo.tabiji.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiCard
import io.github.abecedapo.tabiji.anki.AnkiDeck
import io.github.abecedapo.tabiji.anki.AnkiGrade
import io.github.abecedapo.tabiji.anki.FakeAnki
import io.github.abecedapo.tabiji.game.CardTable
import io.github.abecedapo.tabiji.game.Drawn
import io.github.abecedapo.tabiji.game.VoiceState
import io.github.abecedapo.tabiji.learn.Branch
import io.github.abecedapo.tabiji.learn.DeckChoice
import io.github.abecedapo.tabiji.learn.Decks
import io.github.abecedapo.tabiji.learn.Trial
import io.github.abecedapo.tabiji.world.Attribute
import io.github.abecedapo.tabiji.rules.Taming
import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.game.TameRun
import io.github.abecedapo.tabiji.game.Asking
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DelveRun
import io.github.abecedapo.tabiji.game.DigRun
import io.github.abecedapo.tabiji.game.FishingRun
import io.github.abecedapo.tabiji.game.FriendView
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.GatherRun
import io.github.abecedapo.tabiji.game.HuntRun
import io.github.abecedapo.tabiji.game.KettleRun
import io.github.abecedapo.tabiji.game.KitchenRun
import io.github.abecedapo.tabiji.game.PracticeFight
import io.github.abecedapo.tabiji.game.PuzzleRun
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Battle
import io.github.abecedapo.tabiji.game.Update
import io.github.abecedapo.tabiji.game.UpdateState
import io.github.abecedapo.tabiji.game.Updates
import io.github.abecedapo.tabiji.learn.DareKind
import io.github.abecedapo.tabiji.learn.DareLevel
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.world.DARES
import kotlinx.coroutines.flow.MutableStateFlow
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Deed
import io.github.abecedapo.tabiji.rules.DelveState
import io.github.abecedapo.tabiji.rules.DelveTurn
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Lode
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Rock
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tackle
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.CrossingRounds
import io.github.abecedapo.tabiji.session.DelveRounds
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Member
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.call
import io.github.abecedapo.tabiji.ui.TabijiTheme
import io.github.abecedapo.tabiji.world.*
import io.github.abecedapo.tabiji.world.Cast
import io.github.abecedapo.tabiji.world.Cauldron
import io.github.abecedapo.tabiji.world.brew
import io.github.abecedapo.tabiji.world.Catch
import io.github.abecedapo.tabiji.world.Walk
import io.github.abecedapo.tabiji.world.hooked
import io.github.abecedapo.tabiji.game.CircleView
import io.github.abecedapo.tabiji.game.ContestRun
import io.github.abecedapo.tabiji.game.DuelRun
import io.github.abecedapo.tabiji.game.PartyRun
import io.github.abecedapo.tabiji.rules.Contest
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.session.Call
import io.github.abecedapo.tabiji.session.Circle
import io.github.abecedapo.tabiji.session.Me
import io.github.abecedapo.tabiji.session.Message
import io.github.abecedapo.tabiji.session.Person
import io.github.abecedapo.tabiji.session.Score
import io.github.abecedapo.tabiji.world.Entry
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState
import io.github.abecedapo.tabiji.world.contestDay
import io.github.abecedapo.tabiji.world.meeting
import io.github.abecedapo.tabiji.world.sheet
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Draws the computer's screens to desktop/build/screens and checks what only a computer has. */
class DesktopTest {
    private val folder = Files.createTempDirectory("tabiji")

    /** [taps] are places that are clicked before the picture is taken. */
    private fun draw(name: String, state: GameState, dark: Boolean = false, width: Int = 1080, height: Int = 760, taps: List<Offset> = emptyList(), computer: Computer = Computer()) {
        val controller = Controller(FileMemory(folder.resolve("draw")), InMemoryServer(), CoroutineScope(Dispatchers.Default), Dispatchers.Default, world) { 7L }
        val scene = ImageComposeScene(width, height, Density(1f)) {
            val art = remember { loadArt() }
            TabijiTheme(GameFont, dark) { TabijiScreens(state, controller, art, computer) }
        }
        var at = 0L
        for (t in taps) {
            scene.render(at)
            scene.sendPointerEvent(PointerEventType.Press, t); scene.sendPointerEvent(PointerEventType.Release, t)
            repeat(3) { at += 400_000_000L; scene.render(at) }
        }
        val file = File("build/screens/$name.png")
        file.parentFile.mkdirs()
        file.writeBytes(scene.render(at).encodeToData()!!.bytes)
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

    /** A real game up to some moment. */
    private fun played(hero: Hero = marcel, study: Study = Study(), what: Controller.() -> Unit): GameState {
        val memory = FileMemory(Files.createTempDirectory("tabiji").resolve("player.properties"))
        memory.write(io.github.abecedapo.tabiji.game.Memory.HERO, Saves.write(hero.copy(friend = null)))
        memory.write(io.github.abecedapo.tabiji.game.Memory.STUDY, Study.write(study))
        val scope = CoroutineScope(Dispatchers.Unconfined)
        return Controller(memory, null, scope, Dispatchers.Unconfined, world, { noon.millis }) { 11L }.apply(what).state.value.also { scope.cancel() }
    }

    private fun Controller.right() { val a = state.value.asking ?: return goOn(); if (a.teaches) understood(); answer(a.question.right) }
    private fun Controller.wrong() { val a = state.value.asking ?: return goOn(); if (a.teaches) understood(); answer("x") }

    private fun heavyRound(seat: Int): GameState {
        val party = listOf(world.card(marcel), zan)
        var fight = Fight.start(3, party.map { it.loadout })
        val results = mutableListOf<RoundResult>()
        while (fight.intent !is Intent.Heavy) {
            val r = Fight.resolve(fight, if (fight.yours) mapOf(0 to Deed.MISS, 1 to Deed.HIT) else mapOf(0 to Deed.BLOCK, 1 to Deed.BLOCK))
            results += r
            fight = r.state
        }
        return GameState(
            screen = Screen.FIGHT, online = true, counts = true,
            asking = (fight.intent as Intent.Heavy).let { h -> Asking(Battle(teacher).call(h.call, h.direction), fight.round, strikes = false, blind = h.wordSeat != seat) },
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
        val everything = Study(lessons = teacher.lessons.lessons.map { it.id }.toSet())
        val angler = marcel.copy(
            place = "pond", friend = null, known = world.content.places.keys, unlocked = setOf("gathering", "fishing", "hunting", "workshop"), learned = setOf("lesson.h2", "chapter.hiragana", "chapter.katakana", "chapter.being"),
            done = listOf("boar", "letters", "herbs", "rod", "hunt").flatMap { q -> listOf(Done("start.$q")) + world.content.quests.getValue(q).steps.map { Done(it.id) } } + Done("start.wheel") + world.content.quests.getValue("wheel").steps.take(6).map { Done(it.id) },
            bag = marcel.bag + mapOf("rod.willow" to 1, "scales" to 9, "fibre" to 4, "silk" to 2, "bait.worm" to 6, "sickle" to 1), catches = mapOf("fish.koi" to Catch(2, 60)),
            worn = marcel.worn + mapOf(Slot.BODY to "vest.scale", Slot.HEAD to "cap.scale"),
        )
        val cast = world.content.fish.getValue("fish.iwana").let { f -> Cast("race", f, 33, 5, Angling.signals(5, f.temper), Tackle(1, 1)) }
        draw("pond", game(angler).copy(friend = FriendView(), study = everything))
        draw("fishing", game(angler, Screen.FISHING).copy(friend = FriendView(), study = everything, calm = true, fishing = FishingRun("race", "bait.worm", cast, line = cast.hooked(), signal = 0)))
        draw("fishing-choose", game(angler, Screen.FISHING, Moment(noon.millis + Moment.DAY / 4)).copy(friend = FriendView(), study = everything, calm = true, fishing = FishingRun("race", "bait.worm")))
        draw("gathering", game(angler, Screen.GATHERING).copy(friend = FriendView(), study = everything, gathering = GatherRun(Walk("pond", 1, listOf("pond.reeds", "pond.yomogi", "pond.worm")))))
        draw("workshop", game(angler.copy(place = "mill"), Screen.WORKSHOP).copy(friend = FriendView(), study = everything))
        draw("book", game(angler, Screen.BOOK).copy(friend = FriendView(), study = everything))
        draw("sentences", game(angler, Screen.LESSON).copy(friend = FriendView(), study = teacher.startLesson(everything, "g4", true, Random(1))))
        draw("salamander", game(angler, Screen.FIGHT).copy(foe = "salamander", counts = true, study = everything, practice = PracticeFight(generateSequence(Fight.start(3, listOf(world.loadout(angler)), Breed.SALAMANDER)) { Fight.resolve(it, mapOf(0 to Deed.of(if (it.yours) "0" else "1")!!)).state }.first { it.intent is Intent.Heavy })))
        // The hill
        val miner = angler.copy(
            done = world.content.quests.values.filter { it.id != "below" }.flatMap { q -> listOf(Done("start.${q.id}")) + q.steps.map { Done(it.id) } }, unlocked = world.content.unlocks.map { it.id }.toSet(), xp = 5200, depth = 1, place = "minehead",
            learned = world.content.quests.values.flatMap { q -> q.steps.mapNotNull { it.learned } }.toSet() + setOf("chapter.adjectives", "chapter.places", "chapter.clauses"),
            bag = angler.bag + mapOf("pick.iron" to 1, "ore.iron" to 6, "coal" to 4, "branch.oak" to 3, "resin" to 2, "leek" to 2, "salt" to 2, "meat" to 3), beasts = mapOf("deer" to Sighting(2, 1)),
            worn = mapOf(Slot.WEAPON to "sword.iron_fine", Slot.BODY to "mail.iron_fine", Slot.HEAD to "helm.copper", Slot.FEET to "boots.trail"),
        )
        fun hill(place: String, screen: Screen = Screen.WORLD) = game(miner.copy(place = place, friend = null), screen).copy(friend = FriendView(), study = everything)
        val rounds = DelveRounds("deep")
        fun mine(stop: (DelveState) -> Boolean): GameState {
            for (seed in 1L..300L) {
                var s = rounds.start(seed, listOf(world.card(miner).copy(lessons = everything.lessons.toList())))
                val turns = mutableListOf<DelveTurn>()
                while (!s.over && !stop(s)) turns += rounds.resolve(s, mapOf(0 to (s.fight?.let { f -> if (f.yours) Deed.HIT else Deed.BLOCK }?.wire ?: s.lock?.right?.toString() ?: "0"))).also { s = it.state }
                if (stop(s)) return hill("minehead", Screen.DELVE).copy(delve = DelveRun("deep", s, "k", turns), counts = true)
            }
            error("No such chamber")
        }
        draw("mine", hill("minehead"))
        draw("dig", hill("minehead", Screen.DIGGING).copy(digging = DigRun("grey", Digging.open(3, Rock.SLATE, world.content.veins.getValue("grey").second.lodes.map { Lode(it.item, it.weight, it.from) }, 6).let { Digging.stroke(Digging.stroke(it, Stroke.SWING), Stroke.TAP) })))
        draw("kitchen", hill("inn", Screen.KITCHEN).copy(kitchen = KitchenRun(world.pot(Kettle("stew", "stew.meat", Quality.MASTER, 7, 5, listOf(0))))).let { it.copy(hero = it.hero!!.copy(pot = Kettle("stew", "stew.meat", Quality.MASTER, 7, 5, listOf(0)))) })
        draw("track", hill("slope", Screen.TRACKING).copy(hunt = HuntRun(Trail(world.content.quarries.getValue("deer"), 5, true), Tracking.start(5, world.content.quarries.getValue("deer").beast, 5, 20, true))))
        draw("orders", hill("market", Screen.ORDERS))
        draw("forge", hill("forge", Screen.WORKSHOP))
        draw("mine-doors", mine { it.doors.size == 2 })
        draw("mine-lock", mine { it.lock != null && it.at > 0 })
        draw("mine-camp", mine { it.here?.chamber == Chamber.CAMP }, dark = true)
        val guardian = mine { it.fight?.intent == Intent.Seal }
        draw("mine-guardian", guardian)
        // Fights as they are played
        draw("fight-new", played { practise() })
        draw("fight-first", played { practise(); understood() })
        draw("fight-type", played(study = learned("h1", "h2", "h3")) { practise(); right() })
        draw("fight-mistake", played(study = learned("h1", "h2")) { practise(); wrong() })
        draw("fight-late", played(study = learned("h1", "h2", "h3")) { practise(); right(); late() }, dark = true)
        draw("fight-won", played(study = learned("h1", "h2", "h3")) { practise(); while (state.value.fight?.over == false) right() })
        draw("fight-help", played(angler, everything) { fightAlone(); toggleHelp() })
        draw("fight-large", played(miner.copy(place = "clearing"), everything) { fightAlone(); right(); right() }, width = 1600, height = 900)
        draw("fight-low", played(study = learned("h1", "h2", "h3")) { practise() }, width = 1100, height = 620)
        draw("fight-phone", played(study = learned("h1", "h2", "h3")) { practise(); right() }, width = 400, height = 800)
        draw("exam", played(study = learned(*teacher.lessons.chapters[0].lessons.map { it.id }.toTypedArray())) { takeExam("hiragana") })
        draw("exam-lost", played { takeExam("hiragana"); while (state.value.fight?.over == false) wrong() })
        draw("exam-ready", played(study = learned(*teacher.lessons.chapters[0].lessons.map { it.id }.toTypedArray())) { open(Screen.WORLD) })
        draw("check", played { startCheck() })
        draw("check-done", played { startCheck(); while (!state.value.check!!.done) checked(state.value.check!!.let { c -> if (c.at < 5) c.question.right else null }) })
        draw("restyle", played { open(Screen.RESTYLE) })
        val mixed = marcel.copy(look = marcel.look.copy(hair = "wavy", hairColour = "#2FA8C8", eyes = "lashes", mark = "freckles", band = "goggles", outfit = "#7A3E9D"))
        draw("mixer", played(mixed) { open(Screen.RESTYLE) })
        for ((i, name) in listOf("face", "details", "clothes", "extras").withIndex()) draw("restyle-$name", played(mixed) { open(Screen.RESTYLE) }, taps = listOf(Offset(642f + 113 * i, 84f)))
        val some = learned("h1", "h2", "h3", "h4")
        draw("dares", played(study = some) { open(Screen.DARES) })
        for (i in 0 until DARES) draw("dare-$i", played(study = some) { desk.startDare(i, DareLevel.MEDIUM) })
        draw("dare-row", played(study = some) { desk.startDare(DareKind.entries.indices.first { desk.dares.of(state.value.day)[it] == DareKind.MEMORY }, DareLevel.HARD); desk.hideRow() })
        draw("dare-won", played(study = some) { desk.startDare(1, DareLevel.EASY); while (state.value.dare?.over == false) { desk.hideRow(); desk.answerDare(state.value.dare!!.now.question.right) } })
        val fresh = object : Updates { override val state = MutableStateFlow(Update(UpdateState.READY, "0.14.0")); override fun look() = Unit; override fun restartNow() = Unit }
        draw("new-version", game(), computer = Computer(fresh))
        draw("settings", game(screen = Screen.MORE))
        for ((i, name) in listOf("learning", "save", "more").withIndex()) draw("settings-$name", game(screen = Screen.MORE), taps = listOf(Offset(520f + 129 * i, if (i == 2) 157f else 85f)), computer = if (i == 2) Computer(fresh) else Computer())
        // The valley
        val settled = miner.copy(
            learned = miner.learned + listOf("chapter.polite", "chapter.questions"), coins = 640, choices = mapOf("empty.choice" to "both"),
            bag = miner.bag + mapOf("bamboo" to 14, "branch.oak" to 14, "fibre" to 12, "paper" to 5, "cucumber" to 3, "leek" to 4, "rice" to 6, "goods.fan" to 2, "daruma" to 1, "fillet" to 3, "plum" to 3),
            marks = listOf("room.garden", "room.shelf", "room.yard", "gave.coal", "gave.salt", "gave.fish.koi", "gave.sage", "gave.goods.fan", "plant.0.${noon.millis / 3_600_000 - 9}.cucumber", "plant.2.${noon.millis / 3_600_000 - 2}.rice").map { Done(it, sent = true) },
            pets = mapOf("cat" to Mate("Tama", 320, noon.millis, learned = mapOf(5 to "cat.claw")), "owl" to Mate("Fuku", 90, noon.millis, coat = "snow")), pet = "cat", chest = mapOf("silk" to 4, "ore.copper" to 9), shelf = listOf("fox.wood", "cup.two"),
        )
        fun valley(place: String, screen: Screen = Screen.WORLD, hour: Moment = noon) = game(settled.copy(place = place, friend = null), screen, hour).copy(friend = FriendView(), study = everything)
        draw("street", valley("street", hour = Moment(noon.millis + Moment.DAY / 4)))
        draw("house", valley("home"))
        draw("house-rooms", valley("home", Screen.HOUSE).let { it.copy(hero = it.hero!!.copy(marks = it.hero!!.marks.filter { m -> !m.step.startsWith("plant") })) })
        draw("house-garden", valley("home", Screen.HOUSE))
        draw("museum", valley("museum", Screen.MUSEUM))
        draw("pets", valley("grove", Screen.PETS))
        draw("taming", valley("grove", Screen.TAMING, Moment(noon.millis - Moment.DAY / 4)).copy(taming = TameRun("fox", Taming.start(3, 0, true).let { it.answer(it.mood!!.right) }, Patience.STILL)))
        draw("map-valley", valley("grove", Screen.MAP), dark = true)
        // The coast, the temple and the wilds
        val traveller = settled.copy(
            learned = settled.learned + teacher.lessons.chapters.map { "chapter.${it.id}" }, xp = 13_500, depth = 3, deepest = mapOf("halls" to 1),
            bag = settled.bag + mapOf("glass.sea" to 9, "bronze.old" to 11, "sulphur" to 3, "lily.fire" to 4, "lotus" to 4, "ginseng" to 2, "iron.star" to 5, "obsidian" to 4, "draught.stone_fine" to 2, "kelp" to 4),
            worn = mapOf(Slot.WEAPON to "sword.star_fine", Slot.BODY to "mail.bronze_fine", Slot.HEAD to "helm.bronze_fine", Slot.HANDS to "gloves.oni", Slot.FEET to "geta.tengu"), skills = mapOf(Skill.BREWING to 120, Skill.CRAFTING to 700, Skill.FISHING to 900),
        )
        fun far(place: String, screen: Screen = Screen.WORLD, hour: Moment = noon) = game(traveller.copy(place = place, friend = null), screen, hour).copy(friend = FriendView(), study = everything)
        draw("harbour", far("harbour", hour = Moment(noon.millis + Moment.DAY / 4)))
        draw("forum", far("forum"))
        draw("temple", far("temple"))
        draw("crater", far("crater"), dark = true)
        draw("spring", far("spring"), width = 1600, height = 900)
        draw("map-coast", far("beach", Screen.MAP))
        draw("map-summit", far("temple", Screen.MAP))
        draw("anvil", far("ashgate", Screen.WORKSHOP))
        val cauldron = world.content.recipes.values.first { it.makes == "draught.fire" }.let { r -> Cauldron(r.id, 5, 5) }.let { c -> world.brew(c).let { b -> c.copy(acts = b.sights.take(2).map(b::right)) } }
        fun kettle(at: Cauldron) = far("kettle", Screen.KETTLE).let { g -> g.copy(hero = g.hero!!.copy(brew = at), kettle = KettleRun(world.brew(at))) }
        draw("kettle", kettle(cauldron))
        draw("kettle-low", kettle(cauldron.copy(told = true)), width = 1100, height = 620, dark = true)
        draw("stones", far("forum", Screen.PUZZLE).copy(puzzle = world.content.puzzles.getValue("stones").second.let { PuzzleRun(it, CrossingRounds(teacher.lessons, it.script).start(5, listOf(world.card(traveller).copy(lessons = everything.lessons.toList())))) }))
        draw("halls", far("forum", Screen.DELVE).let { g -> DelveRounds("throne").start(3, listOf(world.card(traveller).copy(lessons = everything.lessons.toList()))).let { s -> g.copy(delve = DelveRun("throne", s, "k"), counts = true) } })
        fun duel(id: String, stop: (io.github.abecedapo.tabiji.rules.FightState) -> Boolean) = far(world.content.foes.getValue(id).first.id, Screen.FIGHT).copy(foe = id, counts = true, practice = PracticeFight(generateSequence(Fight.start(3, listOf(world.loadout(traveller)), Breed.of(id))) { Fight.resolve(it, mapOf(0 to if (it.yours) Deed.HIT else Deed.BLOCK)).state }.first(stop)))
        draw("dragon", duel("dragon") { it.intent is Intent.Heavy })
        draw("oni", duel("oni") { it.round == 2 }, width = 1600, height = 900)
        // Friends, contests and duels
        val bor = traveller.copy(name = "Bor", look = Look("umber", "tied", "amber", "madder", "pine"), place = "harbour")
        fun friend(id: String, h: Hero, idle: Int, unread: Int = 0) = Person(id, h.name, h.name.lowercase(), "K7RWQ2XB", "I fish more than I should.", world.card(h), world.sheet(h, true), idle, unread = unread)
        val circle = CircleView(
            Circle(
                Me("me", "M4RC3L7Q", "marcel_r", "On the way to N3."), listOf(friend("b", bor, 10), friend("e", traveller.copy(name = "Eva", look = Look("fair", "long", "chestnut", "plum", "wheat"), worn = marcel.worn), 90_000, 2)),
                calls = listOf(Call("s", "b", "Bor", "deep", 4, 2, 4)), trades = listOf(Trade("t", "b", "Bor", false, "iron.star", 1, "coins", 120, TradeState.OPEN)), scores = listOf(Score("b", noon.contestDay, "fishing", 212)),
            ), connected = true,
        )
        fun social(screen: Screen, view: CircleView = circle, place: String = "minehead") = far(place, screen).let { g -> g.copy(hero = g.hero!!.copy(coins = 340, contests = mapOf("fishing" to Entry(noon.contestDay, 168, 2)), ribbons = mapOf("fishing.1" to 2, "words.2" to 1), duels = mapOf("gen" to 2)), circle = view) }
        draw("friends", social(Screen.FRIENDS))
        draw("person", social(Screen.PERSON, circle.copy(person = circle.friend("b"))))
        draw("me", social(Screen.ME), dark = true)
        draw("trade", social(Screen.TRADE, circle.copy(person = circle.friend("b"))))
        draw("chat", social(Screen.CHAT, circle.copy(person = circle.friend("e"), chats = mapOf("e" to listOf(Message(1, "a", false, "あした いく？", 5000), Message(2, "b", true, "いく！ But first the harbour.", 300))))))
        draw("party", social(Screen.PARTY, circle.copy(party = PartyRun(SessionInfo("s", "", 1, 4, 0, "deep", true), "deep", listOf(Member(0, "Marcel", 0, world.card(traveller)), Member(1, "Bor", 0, world.card(bor))), 0, listOf("Bor", "Eva")))))
        draw("contests", social(Screen.CONTESTS))
        draw("contest", social(Screen.CONTEST).copy(contest = ContestRun(world.meeting(noon.contestDay, Discipline.FISHING), line = Angling.hooked(3, world.meeting(noon.contestDay, Discipline.FISHING).fish[0].temper, Contest.TACKLE))))
        draw("duels", social(Screen.DUELS))
        val sparring = Duel.start(11).let { s -> val r = Duel.resolve(s, mapOf(0 to Choice.ATTACK, 1 to Choice.GUARD)); DuelRun(r.state, world.content.rivals[4], "Tsubaki", "k", listOf(r)) }
        draw("duel", social(Screen.DUEL).copy(duel = sparring))
        draw("duel-low", social(Screen.DUEL).copy(duel = sparring), width = 1100, height = 620, dark = true)
        draw("feats", social(Screen.FEATS))
        fun four(at: Int) = listOf(marcel, bor, traveller, marcel.copy(name = "Eva", look = Look("fair", "long", "chestnut", "plum", "wheat"))).map(world::card).let { party ->
            var f = Fight.start(3, party.map { it.loadout }); val results = mutableListOf<RoundResult>()
            while (f.round < at) { val r = Fight.resolve(f, f.activeSeats.associateWith { if (f.yours) Deed.HIT else Deed.GRAZE }); results += r; f = r.state }
            social(Screen.FIGHT).copy(foe = "boar", counts = true, coop = CoopView(SessionInfo("s", "", 3, 4, 0), true, party.mapIndexed { i, c -> Member(i, c.name, 0, c) }, f, f.round, f.over, f.checksum(), results, null, listOf(0, 3), Trouble.NONE, 18))
        }
        draw("fight-four", four(3))
        draw("fight", heavyRound(0))
        draw("fight-dark", heavyRound(1), dark = true)
        draw("fight-start", GameState(screen = Screen.FIGHT, practice = PracticeFight(Fight.start(5, 1))))
        draw("fight-narrow", heavyRound(0), width = 400, height = 760)
        draw("drawings", GameState(screen = Screen.DRAWINGS))
        // Training, the book, listening, and cards from another app.
        val scholar = teacher.lessons.chapters.dropLast(2).fold(Study()) { a, ch -> runThrough(teacher.startExam(a, ch.id, Random(1)), noonDay - 20) }.let { runThrough(teacher.startStory(it, "r1", Random(1)), noonDay - 5) }.copy(trials = List(4) { Trial("g:に", "g:で") })
        val scholarly = scholar.copy(plan = io.github.abecedapo.tabiji.learn.Tutor(teacher).plan(scholar, noonDay, true).copy(done = setOf(0)), trained = mapOf(noonDay to 1, noonDay - 1 to 3))
        val pupil = marcel.copy(known = world.content.places.keys, place = "school", practice = mapOf(Attribute.WISDOM to 260, Attribute.DEFENSE to 95), schooled = mapOf(Attribute.WISDOM to 3))
        fun knowing(screen: Screen, study: Study = scholarly) = game(pupil, screen).copy(study = study, voice = io.github.abecedapo.tabiji.game.VoiceState.READY)
        draw("training", knowing(Screen.LEARN))
        draw("known", knowing(Screen.KNOWN))
        draw("pages", knowing(Screen.PAGES), dark = true)
        draw("page-read", knowing(Screen.LESSON, teacher.startStory(scholarly, "r5", Random(1))))
        draw("page-asked", knowing(Screen.LESSON, teacher.turn(teacher.startStory(scholarly, "r5", Random(1)), Random(1))))
        draw("world-job", knowing(Screen.WORLD))
        val core = DeckChoice(1, "Core 2k::Vocabulary", Branch.VOCABULARY)
        val decks = listOf(AnkiDeck(1, core.name, 2, 31, 20), AnkiDeck(2, "Kanji", 0, 12, 10))
        val mine = scholarly.copy(decks = Decks(listOf(core)))
        draw("cards-decks", knowing(Screen.CARDS, mine).copy(cards = CardTable(AnkiAccess.READY, decks)))
        draw("cards-back", knowing(Screen.CARDS, mine).copy(cards = CardTable(AnkiAccess.READY, decks, running = true, open = true, queue = listOf(Drawn(core, AnkiCard(1, 0, "経験", "けいけん\nexperience", listOf("<10m", "2d", "6d", "14d")))))))
        draw("cards-none", GameState(screen = Screen.CARDS, cards = CardTable(AnkiAccess.NOT_FOUND)))
    }

    /** Number keys reach everything that the new screens offer. */
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun `the keyboard is enough in the hill`() = runBlocking {
        val memory = FileMemory(folder.resolve("keys/player.properties"))
        val hero = marcel.copy(
            friend = null, place = "minehead", known = world.content.places.keys, unlocked = world.content.unlocks.map { it.id }.toSet(), xp = 6000, depth = 0, learned = Teacher(Lessons.load()).lessons.chapters.map { "chapter.${it.id}" }.toSet(),
            done = world.content.quests.values.filter { it.id != "below" }.flatMap { q -> listOf(Done("start.${q.id}")) + q.steps.map { Done(it.id) } }, bag = mapOf("pick.iron" to 1, "remedy" to 3, "lily.fire" to 2, "sulphur" to 4),
            worn = mapOf(Slot.WEAPON to "sword.iron_fine", Slot.BODY to "mail.iron_fine"),
        )
        memory.write(io.github.abecedapo.tabiji.game.Memory.HERO, Saves.write(hero))
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val controller = Controller(memory, null, scope, Dispatchers.Unconfined, world) { 11L }
        fun press(key: Key) = controller.onKey(KeyEvent(key, KeyEventType.KeyDown))
        controller.field.openVeins()
        assertTrue(press(Key.One))
        assertEquals("red", controller.state.value.digging!!.vein)
        assertTrue(press(Key.One) && press(Key.Two) && press(Key.Four))
        assertTrue(controller.state.value.digging!!.shaft.over)
        assertTrue(press(Key.Enter))
        assertEquals(Screen.WORLD, controller.state.value.screen)
        controller.delveAlone("deep")
        var pressed = 0
        while (!controller.state.value.delve!!.state.over && pressed++ < 2000) {
            // A word is typed into its field, everything else has a key.
            if (controller.state.value.asking?.question?.ask in listOf(Ask.TYPE, Ask.BUILD)) controller.answer("x")
            else if (!press(Key.Enter)) press(listOf(Key.One, Key.Two, Key.Three)[pressed % 3])
        }
        assertTrue("nothing got stuck: ${controller.state.value.let { g -> "${g.asking} ${g.told} ${g.delve!!.state.fight?.intent} ${g.delve!!.state.here} ${g.delve!!.state.doors} ${g.help} ${g.delve!!.entered}" }}", controller.state.value.delve!!.state.over)
        assertTrue(press(Key.Enter))
        assertEquals(Screen.WORLD, controller.state.value.screen)
        controller.travel("kettle")
        controller.field.openKettle()
        controller.field.steep(world.content.recipes.values.first { it.makes == "draught.fire" }.id)
        repeat(6) { assertTrue(press(listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.One)[it])) }
        assertTrue(controller.state.value.kettle.made!!.startsWith("draught.fire"))
        assertTrue(press(Key.Enter))
        assertEquals(Screen.WORLD, controller.state.value.screen)
        // Contests and duels
        val keys = listOf(Key.One, Key.Two, Key.Three)
        controller.arena.open(Discipline.FISHING)
        repeat(3) {
            assertTrue(press(Key.Enter))
            while (!controller.state.value.contest!!.line!!.over) assertTrue(press(keys[Angling.best(controller.state.value.contest!!.line!!).ordinal]))
            if (it < 2) assertTrue(press(Key.Enter))
        }
        assertTrue(controller.state.value.contest!!.over && controller.state.value.contest!!.sum > 100)
        assertTrue(press(Key.Enter))
        assertEquals(Screen.CONTESTS, controller.state.value.screen)
        controller.arena.duel(world.content.rivals[0])
        while (!controller.state.value.duel!!.state.over) { press(Key.Five); press(Key.One) }
        assertTrue(press(Key.Enter))
        assertEquals(Screen.DUELS, controller.state.value.screen)
        scope.cancel()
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

    private val noonDay = GameState(now = noon).day
    private fun runThrough(start: Study, day: Long): Study {
        var a = start
        while (true) {
            teacher.finish(a, day)?.let { return it.first }
            val q = (a.running!!.page as? Page.Asked)?.question
            if (q != null) a = teacher.answer(a, q.right, 3, day, Random(1))
            if (a.running?.verdict != null || q == null) a = teacher.turn(a, Random(1))
        }
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun `the keyboard is enough for own cards and for the book`() = runBlocking {
        val memory = FileMemory(folder.resolve("cards/player.properties"))
        memory.write(io.github.abecedapo.tabiji.game.Memory.HERO, Saves.write(marcel))
        memory.write(io.github.abecedapo.tabiji.game.Memory.STUDY, Study.write(teacher.lessons.chapters.take(7).fold(Study()) { a, ch -> runThrough(teacher.startExam(a, ch.id, Random(1)), noonDay) }))
        val controller = Controller(memory, null, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, world) { 11L }
        fun press(key: Key) = controller.onKey(KeyEvent(key, KeyEventType.KeyDown))
        val anki = FakeAnki("Core" to List(3) { FakeAnki.card(it + 1L, "w$it", "m$it") })
        controller.open(Screen.CARDS)
        controller.cards.look(anki)
        controller.cards.toggle(controller.state.value.cards.decks!!.single())
        controller.cards.begin()
        assertTrue(!press(Key.Three))
        assertTrue(press(Key.Enter) && press(Key.Two))
        assertTrue(press(Key.Enter) && press(Key.Enter))
        assertTrue(press(Key.Enter) && press(Key.Four))
        assertEquals(listOf(AnkiGrade.HARD, AnkiGrade.GOOD, AnkiGrade.EASY), anki.answers.map { it.second })
        assertTrue(controller.state.value.cards.finished && press(Key.Enter))
        assertTrue(!controller.state.value.cards.running)
        controller.desk.startStory("r1")
        assertTrue("away from the page", press(Key.Enter))
        assertTrue("the first of four answers", press(Key.One))
    }

    @Test
    fun `the voice helper gets texts that nobody can take for commands`() {
        val heard = folder.resolve("heard.txt")
        val voice = ComputerVoice { ProcessBuilder("sh", "-c", "echo ready; while read l; do echo \"\$l\" >> $heard; done").start() }
        voice.say("early")
        voice.look().join(5000)
        assertEquals(VoiceState.READY, voice.state.value)
        voice.say("ねこは さかなを たべた")
        voice.say("'; rm -rf ~ #", slow = true)
        voice.stop()
        var lines = emptyList<String>()
        repeat(50) { if (lines.size < 3) { Thread.sleep(50); lines = if (Files.exists(heard)) Files.readAllLines(heard) else emptyList() } }
        assertEquals("nothing is said before the helper is there", 3, lines.size)
        fun text(line: String) = String(java.util.Base64.getDecoder().decode(line.drop(2)))
        assertEquals("n", lines[0].take(1)); assertEquals("ねこは さかなを たべた", text(lines[0]))
        assertEquals("s", lines[1].take(1)); assertEquals("'; rm -rf ~ #", text(lines[1]))
        assertEquals("q", lines[2])
        assertEquals("a computer without a Japanese voice", VoiceState.MISSING, ComputerVoice { ProcessBuilder("echo", "none").start() }.also { it.look().join(5000) }.state.value)
        assertEquals("no Windows at all", VoiceState.MISSING, ComputerVoice { null }.also { it.look().join(5000) }.state.value)
        assertTrue("the script is one argument", '"' !in File("src/main/resources/voice.ps1").readText())
    }
}
