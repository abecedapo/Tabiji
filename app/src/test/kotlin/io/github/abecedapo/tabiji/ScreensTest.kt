package io.github.abecedapo.tabiji

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.abecedapo.tabiji.anki.AnkiDroid
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.game.Asking
import io.github.abecedapo.tabiji.game.BenchRun
import io.github.abecedapo.tabiji.game.Conflict
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DelveRun
import io.github.abecedapo.tabiji.game.DigRun
import io.github.abecedapo.tabiji.game.FishingRun
import io.github.abecedapo.tabiji.game.FriendView
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.GatherRun
import io.github.abecedapo.tabiji.game.HaulRun
import io.github.abecedapo.tabiji.game.HuntRun
import io.github.abecedapo.tabiji.game.KettleRun
import io.github.abecedapo.tabiji.game.KitchenRun
import io.github.abecedapo.tabiji.game.Pulled
import io.github.abecedapo.tabiji.game.PuzzleRun
import io.github.abecedapo.tabiji.game.RestorePoint
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.Sheet
import io.github.abecedapo.tabiji.game.StudyTimer
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Standing
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Trial
import io.github.abecedapo.tabiji.rules.Act
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.DelveState
import io.github.abecedapo.tabiji.rules.DelveTurn
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.HaulTurn
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.LineEnd
import io.github.abecedapo.tabiji.rules.Lode
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.game.PracticeFight
import io.github.abecedapo.tabiji.game.TameRun
import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.rules.Taming
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.rules.Signal
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tackle
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.rules.Trap
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.CrossingRounds
import io.github.abecedapo.tabiji.session.DelveRounds
import io.github.abecedapo.tabiji.session.HaulRounds
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Member
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.ui.Platform
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme
import io.github.abecedapo.tabiji.ui.japanese
import io.github.abecedapo.tabiji.world.*
import io.github.abecedapo.tabiji.world.Cast
import io.github.abecedapo.tabiji.world.Cauldron
import io.github.abecedapo.tabiji.world.brew
import io.github.abecedapo.tabiji.world.Catch
import io.github.abecedapo.tabiji.world.Growth
import io.github.abecedapo.tabiji.world.Kettle
import io.github.abecedapo.tabiji.world.Sighting
import io.github.abecedapo.tabiji.world.Trail
import io.github.abecedapo.tabiji.world.Walk
import io.github.abecedapo.tabiji.world.Work
import io.github.abecedapo.tabiji.world.hooked
import io.github.abecedapo.tabiji.world.pot
import io.github.abecedapo.tabiji.game.CircleView
import io.github.abecedapo.tabiji.game.ContestRun
import io.github.abecedapo.tabiji.game.DuelRun
import io.github.abecedapo.tabiji.game.PartyRun
import io.github.abecedapo.tabiji.game.Saying
import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiCard
import io.github.abecedapo.tabiji.anki.AnkiDeck
import io.github.abecedapo.tabiji.game.CardTable
import io.github.abecedapo.tabiji.game.Drawn
import io.github.abecedapo.tabiji.game.Voice
import io.github.abecedapo.tabiji.game.VoiceState
import io.github.abecedapo.tabiji.learn.Branch
import io.github.abecedapo.tabiji.learn.DeckChoice
import io.github.abecedapo.tabiji.learn.Decks
import io.github.abecedapo.tabiji.learn.Tally
import io.github.abecedapo.tabiji.learn.Tutor
import io.github.abecedapo.tabiji.learn.Ended
import io.github.abecedapo.tabiji.learn.QuizKind
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.rules.Contest
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.session.Call
import io.github.abecedapo.tabiji.session.Circle
import io.github.abecedapo.tabiji.session.Me
import io.github.abecedapo.tabiji.session.Message
import io.github.abecedapo.tabiji.session.Person
import io.github.abecedapo.tabiji.session.Relation
import io.github.abecedapo.tabiji.session.Score
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState
import io.github.abecedapo.tabiji.world.contestDay
import io.github.abecedapo.tabiji.world.meeting
import io.github.abecedapo.tabiji.world.sheet
import androidx.compose.ui.test.onAllNodesWithContentDescription
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen to app/build/screens. Look at them before a release. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun art() = ArtLibrary.parse(rule.activity.assets.open("art.json").use { it.readBytes().decodeToString() })

    /** A voice that says nothing, but is there. */
    private class Quiet(now: VoiceState) : Voice {
        override val state = kotlinx.coroutines.flow.MutableStateFlow(now)
        override val howToAdd = "This phone has no Japanese voice yet. Search the settings of your phone for text to speech and install Japanese there. After that you can train your ears here."
        override fun say(kana: String, slow: Boolean) = Unit
        override fun stop() = Unit
    }
    private var speaks: Voice = Quiet(VoiceState.READY)

    private val phone = object : Platform {
        override val version = "test"
        override val anki by lazy { AnkiDroid(rule.activity) }
        override val voice get() = speaks
        override val shareLabel = "Send the code"
        override fun requestAnki(onAnswer: () -> Unit) = onAnswer()
        override fun share(code: String, what: io.github.abecedapo.tabiji.ui.Invitation) = Unit

        @Composable
        override fun Back(enabled: Boolean, onBack: () -> Unit) = Unit
    }

    private val world = World(Content.load())
    private val noon = Moment(400_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private val night = Moment(400_000L * Moment.DAY + Moment.DAY * 3 / 4 + 1)

    private fun show(name: String, state: GameState, dark: Boolean = false, then: () -> Unit = {}) {
        val controller = controller()
        rule.setContent {
            TabijiTheme(GameFont, dark) { TabijiScreens(state, controller, art(), phone) }
        }
        rule.waitForIdle()
        then()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun controller() = Controller(FakeMemory("Marcel"), InMemoryServer(), CoroutineScope(Dispatchers.Main), Dispatchers.Main, world) { 7L }

    // ---- States of a game, made with the rules of the world

    private val fresh = world.create("Marcel", Look("fair", "short", "umber", "woad", "madder"), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
    private val zan = world.create("Žan", Look("tan", "curly", "soot", "pine", "amber"), Style.BOW, Difficulty.NORMAL, Reading.KANA).hero.copy(xp = 150, place = "clearing")
    private val steps = world.content.quests.getValue("boar").steps.map { it.id }

    /** The hero after the first [n] steps of the story, with some things in the bag. */
    private fun later(n: Int, place: String) = fresh.copy(
        place = place, xp = 260, points = 1, coins = 64, known = setOf("square", "forge", "market", "riverbank", "edge", "trail", "clearing"),
        done = fresh.done + steps.take(n).mapIndexed { i, s -> Done(s, if (i % 3 == 2) "Žan" else null, true) } + Done("start.pie", sent = true) + Done("start.parcel", sent = true),
        bag = mapOf("remedy" to 3, "berries" to 5, "trout.smoked" to 1, "mushroom.lantern" to 2, "shell.pearl" to 1, "hood.green" to 1, "gloves.work" to 1, "shield.round" to 1, "parcel" to 1, "charm.broken" to 1),
        worn = mapOf(Slot.WEAPON to "sword.worn", Slot.FEET to "boots.trail", Slot.BODY to "vest.padded"),
        words = setOf("hajimemashite", "hai", "ohayou", "konnichiwa", "konbanwa", "hidari", "migi", "ue", "mori", "kawa"),
    )

    private fun paired(hero: Hero) = hero.copy(friend = Bond("duo", "Žan"))
    private fun game(hero: Hero, screen: Screen = Screen.WORLD, now: Moment = noon) = GameState(screen = screen, name = hero.name, online = true, hero = hero, now = now, friend = FriendView(connected = true))
    private fun together(hero: Hero, friendAt: String, screen: Screen = Screen.WORLD, now: Moment = noon, call: String? = null, votes: List<FriendVote> = emptyList(), gifts: List<Gift> = emptyList()) =
        game(paired(hero), screen, now).copy(friend = FriendView(Letter("duo", world.card(zan.copy(place = friendAt)), votes = votes, idle = 3, callsTo = call), gifts, connected = true))

    private fun talk(state: GameState, being: String, id: String? = null) = state.copy(talk = id?.let { Talking(being, it) } ?: world.begin(state.hero!!, being, state.now))

    /** Plays a sensible shared fight until [stop]. */
    private fun shared(seat: Int, seed: Long = 3, stop: (FightState) -> Boolean): GameState {
        val party = listOf(world.card(later(4, "clearing")), world.card(zan))
        var fight = Fight.start(seed, party.map { it.loadout })
        val results = mutableListOf<RoundResult>()
        while (!fight.over && !stop(fight)) {
            val intent = fight.intent
            val pick = fight.activeSeats.associateWith { s ->
                when {
                    intent is Intent.Heavy -> Choice.entries.first { it.braces == intent.direction }
                    intent == Intent.Harden -> Choice.BREAK
                    fight.fighters[s].hp < 25 -> Choice.POTION
                    else -> Choice.ATTACK
                }
            }
            val r = Fight.resolve(fight, pick)
            results += r
            fight = r.state
        }
        return GameState(
            screen = Screen.FIGHT, name = "Marcel", online = true,
            coop = CoopView(
                info = SessionInfo("s", "K7RWQ2", seed, 2, seat), playing = true,
                members = listOf(Member(0, "Marcel", 0, party[0]), Member(1, "Žan", 0, party[1])),
                state = fight, round = fight.round, over = fight.over, checksum = fight.checksum(), results = results, myMove = null,
                waitingFor = listOf(seat), trouble = Trouble.NONE, autoGuardIn = if (fight.round > 1) 24 else null,
            ),
        )
    }

    private val heavy = { f: FightState -> f.intent is Intent.Heavy }
    private fun wordSeat(): Int = (shared(0, stop = heavy).coop!!.fight.intent as Intent.Heavy).wordSeat

    @Test fun title() = show("title", GameState(name = "Marcel", online = true))
    @Test fun titleDark() = show("title-dark", GameState(name = "Marcel", online = true), dark = true)
    @Test fun create() = show("create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))
    @Test fun createLook() = show("create-look", GameState(screen = Screen.CREATE, name = "Marcel", online = true)) {
        rule.onNodeWithText("Long").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Hair colour: Red").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Clothes: Green").performScrollTo().performClick()
        rule.onNodeWithText("Staff").performScrollTo().performClick()
    }
    @Test fun square() = show("world-square", game(fresh))
    @Test fun squareFriend() = show("world-friend", together(later(2, "square"), "square"))
    @Test fun squareDark() = show("world-dark", together(later(2, "square"), "square"), dark = true)
    @Test fun forge() = show("world-forge", game(later(1, "forge")))
    @Test fun market() = show("world-market", game(later(2, "market"), now = Moment(noon.millis + Moment.DAY / 4)))
    @Test fun river() = show("world-river", game(later(2, "riverbank")))
    @Test fun edge() = show("world-edge", game(later(2, "edge")))
    @Test fun trailNight() = show("world-trail-night", game(later(3, "trail"), now = night))
    @Test fun clearing() = show("world-clearing", together(later(4, "clearing"), "clearing"))
    @Test fun hollow() = show("world-hollow", game(later(9, "hollow"), now = night))
    @Test fun called() = show("world-called", together(later(4, "market"), "clearing", call = "boar"))
    @Test fun talkFirst() = show("talk-first", talk(game(fresh), "haru"))
    @Test fun talkCalls() = show("talk-calls", talk(game(later(2, "edge").copy(reading = Reading.KANA)), "gen", "gen.calls")) { rule.onAllNodesWithText("みぎ")[0].performScrollTo().performClick() }
    @Test fun talkGreeting() = show("talk-greeting", talk(game(later(9, "square")).copy(now = night), "haru", "haru.greet"), dark = true)
    @Test fun decideAlone() = show("decide-alone", game(later(7, "square")))
    @Test fun decideTogether() = show("decide-together", together(later(7, "square").let { it.copy(votes = mapOf("boar.choice" to Vote("promise", 0, true))) }, "forge", votes = listOf(FriendVote("boar.choice", "clasp"))))
    @Test fun map() = show("map", together(later(4, "square"), "clearing", Screen.MAP))
    @Test fun journal() = show("journal", together(later(5, "clearing"), "clearing", Screen.JOURNAL))
    @Test fun bag() = show("bag", together(later(4, "square"), "square", Screen.BAG)) { rule.onNodeWithText("Green hood").performClick() }
    @Test fun bagFull() = show("bag-all", game(later(4, "square"), Screen.BAG))
    @Test fun give() = show("bag-give", together(later(4, "square"), "square", Screen.BAG)) {
        rule.onNodeWithText("Red berries").performClick()
        rule.onNodeWithText("Give to Žan").performScrollTo().performClick()
    }
    @Test fun shop() = show("shop", game(later(2, "market"), Screen.SHOP).copy(shop = "mina")) { rule.onNodeWithText("Padded vest").performClick() }
    @Test fun hero() = show("hero", game(later(4, "square"), Screen.HERO))
    @Test fun friendNone() = show("friend-none", game(fresh, Screen.FRIEND))
    @Test fun friendCode() = show("friend-code", game(fresh, Screen.FRIEND).let { it.copy(friend = it.friend.copy(code = "K7RWQ2")) })
    @Test fun friendHere() = show("friend", together(later(5, "square"), "clearing", Screen.FRIEND, gifts = listOf(Gift("a", "remedy", 2, "za boj", mine = false, taken = false), Gift("b", "berries", 4, "", mine = true, taken = true))))
    @Test fun more() = show("more", game(fresh, Screen.MORE))
    @Test fun points() = show("points", game(fresh, Screen.POINTS).copy(points = listOf(RestorePoint("Level 1, Village square", noon.millis - 300_000, Saves.write(fresh)), null, null)))
    @Test fun device() = show("device", game(fresh, Screen.DEVICE).copy(deviceCode = "K7RWQ2XB"))
    @Test fun conflict() = show("conflict", game(fresh).copy(conflict = Conflict("Marcel, level 3, 6 quest steps, Clearing", "Marcel, level 2, 4 quest steps, Forge", 4)))
    @Test fun news() = show("news", game(later(2, "edge")).copy(newsId = 1, news = listOf(News.Got("berries", 2), News.Learned("mori"), News.Stepped("boar.words", "Žan"), News.Level(3))))

    // ---- Learning

    private val teacher = Teacher(Lessons.load()).also { t -> t.meanings = world.content.words.values.associate { it.kana to it.meaning } }
    private val day = game(fresh).day

    /** Runs through whatever is running. [knows] decides about each question by its number. */
    private fun through(start: Study, on: Long, random: Random = Random(1), knows: (Int) -> Boolean = { true }): Study {
        var s = start
        var n = 0
        while (true) {
            teacher.finish(s, on)?.let { return it.first }
            val q = (s.running!!.page as? Page.Asked)?.question
            if (q != null) s = teacher.answer(s, if (knows(n++)) (if (q.ask == Ask.TYPE) q.right else q.right) else q.options.firstOrNull { it != q.right } ?: "x", 3, on, random)
            if (s.running?.verdict != null || q == null) s = teacher.turn(s, random)
        }
    }

    /** Somebody in the middle of hiragana, with a few hard signs. */
    private val learner: Study by lazy {
        var s = Study()
        listOf("h1" to 9L, "h2" to 7L, "h3" to 5L, "h4" to 2L).forEach { (l, ago) -> s = through(teacher.startLesson(s, l, true, Random(1)), day - ago) { it % 9 != 4 } }
        s = through(teacher.startReview(s, day - 2, Random(3)), day - 2) { it % 5 != 3 }
        s.copy(trials = s.trials + List(4) { Trial("ぬ", "め") }, notes = mapOf("ぬ" to io.github.abecedapo.tabiji.learn.Note("Noodles: it ends in a loop", "Žan")))
    }

    /** Moves on to the first page of this kind. */
    private fun page(start: Study, fits: (Page) -> Boolean): Study {
        var s = start
        while (!fits(s.running!!.page!!)) {
            val q = (s.running!!.page as? Page.Asked)?.question
            if (q != null) s = teacher.answer(s, q.right, 3, day, Random(1))
            s = teacher.turn(s, Random(1))
        }
        return s
    }

    private fun lesson(study: Study, hero: Hero = fresh, wrong: Boolean = false): GameState {
        val q = (study.running!!.page as? Page.Asked)?.question
        val s = if (wrong && q != null) teacher.answer(study, q.options.first { it != q.right }, 3, day, Random(1)) else study
        return game(hero, Screen.LESSON).copy(study = s)
    }

    private fun GameState.with(study: Study) = copy(study = study)
    private val learningFriend get() = together(later(4, "school"), "school", Screen.LEARN).let { s ->
        s.copy(friend = s.friend.copy(letter = s.friend.letter!!.let { l -> l.copy(friend = l.friend.copy(week = listOf(true, true, false, false, false, false, false), strong = listOf("ぬ", "れ"), lessons = listOf("h1", "h2")), helps = listOf(Help("x", "れ", mine = false))) }))
    }

    @Test fun learnNew() = show("learn-new", game(fresh, Screen.LEARN))
    @Test fun learn() = show("learn", game(fresh, Screen.LEARN).with(learner))
    @Test fun learnFriend() = show("learn-friend", learningFriend.with(learner))
    @Test fun lessonSay() = show("lesson-say", lesson(teacher.startLesson(Study(), "h1", false, Random(1))))
    @Test fun lessonRule() = show("lesson-rule", lesson(teacher.startLesson(learner, "h8", false, Random(1))))
    @Test fun lessonShow() = show("lesson-show", lesson(page(teacher.startLesson(Study(), "h1", false, Random(1))) { it is Page.Show }))
    @Test fun lessonAsk() = show("lesson-ask", lesson(page(teacher.startLesson(Study(), "h1", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.SOUND }))
    @Test fun lessonSign() = show("lesson-sign", lesson(page(teacher.startLesson(learner, "h3", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.SIGN }))
    @Test fun lessonWrong() = show("lesson-wrong", lesson(page(teacher.startLesson(learner, "h3", true, Random(2))) { it is Page.Asked && it.question.card == "ぬ" }, paired(fresh), wrong = true).let { s -> s.copy(friend = learningFriend.friend) })
    @Test fun lessonBuild() = show("lesson-build", lesson(page(teacher.startLesson(learner, "h4", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.BUILD })) { rule.onAllNodesWithText("Take back").fetchSemanticsNodes() }
    @Test fun lessonType() = show("lesson-type", lesson(page(teacher.startLesson(learner.copy(typing = true), "h4", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.TYPE }))
    @Test fun lessonMeaning() = show("lesson-meaning", lesson(teacher.startReview(listOf("いのしし", "かわ", "もり", "はい", "みぎ").fold(Study()) { s, w -> teacher.meet(s, w, day - 3) }, day, Random(1))))
    @Test fun exam() = show("lesson-exam", lesson(page(teacher.startExam(Study(), "katakana", Random(2))) { it is Page.Asked && it.question.kana.length > 3 && it.question.ask == Ask.SOUND }), dark = true)
    @Test fun result() = show("result-partial", ended(teacher.startExam(Study(), "hiragana", Random(3))) { it > 4 })
    @Test fun resultMastered() = show("result-mastered", ended(teacher.startExam(Study(), "hiragana", Random(3))) { true })

    private fun ended(start: Study, knows: (Int) -> Boolean): GameState {
        var s = start
        var n = 0
        while (true) {
            teacher.finish(s, day)?.let { (after, e) -> return game(fresh, Screen.RESULT).copy(study = after, ended = e, earned = world.studied(fresh, e.reached, true).news) }
            val q = (s.running!!.page as Page.Asked).question
            s = teacher.answer(s, if (knows(n++)) q.right else q.options.first { it != q.right }, 3, day, Random(1))
        }
    }

    @Test fun chart() = show("chart", game(fresh, Screen.CHART).with(learner)) { rule.onNodeWithContentDescription("ぬ, nu, learned").performScrollTo().performClick() }

    // ---- Puzzles

    private val letters = world.content.quests.getValue("letters").steps.map { it.id }

    /** The hero in the second story, before [step]. */
    private fun second(step: String, place: String) = later(9, place).let { h ->
        h.copy(done = h.done + Done("start.letters", sent = true) + letters.takeWhile { it != step }.map { Done(it, sent = true) }, known = h.known + listOf("school", "lake", "island"), learned = setOf("lesson.h1", "chapter.hiragana"))
    }

    private fun puzzle(id: String, seat: Int?, moves: Int, slips: Set<Int> = emptySet(), reader: Int? = null): GameState {
        val (place, puzzle) = world.content.puzzles.getValue(id)
        val rounds = CrossingRounds(teacher.lessons, puzzle.script)
        val all = teacher.lessons.lessons.map { it.id }
        val cards = listOf(world.card(second(puzzle.step, place.id)).copy(lessons = all), world.card(zan).copy(lessons = listOf("h1", "h2", "k1")))
        var state = rounds.start(5, if (seat == null) cards.take(1) else cards)
        val turns = mutableListOf<CrossingTurn>()
        while (!state.over && (turns.size < moves || (reader != null && state.reader != reader))) {
            val right = state.junction.signs.indexOf(state.junction.target)
            turns += rounds.resolve(state, mapOf(state.reader to "${if (turns.size in slips) (right + 1) % 3 else right}")).also { state = it.state }
        }
        val table = seat?.let { CoopView(SessionInfo("s", "K7RWQ2", 5, 2, it, id), true, listOf(Member(0, "Marcel", 0, cards[0]), Member(1, "Žan", 0, cards[1])), state, state.round, state.over, state.checksum(), turns, null, listOf(state.reader), Trouble.NONE) }
        val base = if (seat == null) game(second(puzzle.step, place.id), Screen.PUZZLE) else together(second(puzzle.step, place.id), place.id, Screen.PUZZLE)
        return base.copy(puzzle = PuzzleRun(puzzle, state, turns, seat ?: 0, table), counts = true, study = Study(lessons = all.toSet()), spoils = if (state.over) listOf(News.Experience(70), News.Stepped(puzzle.step, null)) else emptyList())
    }

    @Test fun school() = show("world-school", game(second("letters.hiragana", "school")))
    @Test fun lake() = show("world-lake", game(second("letters.reeds", "lake")).with(Study(lessons = setOf("h1", "h2"))))
    @Test fun lakeFriend() = show("world-lake-friend", together(second("letters.reeds", "lake"), "lake"))
    @Test fun island() = show("world-island", game(second("letters.lamp", "island")))
    @Test fun marketLeo() = show("world-market-leo", game(second("letters.crates", "market")).with(Study(lessons = setOf("k1"))))
    @Test fun talkShiro() = show("talk-shiro", talk(game(second("letters.shiro", "school")), "shiro", "shiro.teach"))
    @Test fun talkLeo() = show("talk-leo", talk(game(second("letters.lamp", "island")), "leo", "leo.crates"))
    @Test fun puzzleStart() = show("puzzle-start", puzzle("reeds", null, 0))
    @Test fun puzzleSlip() = show("puzzle-slip", puzzle("reeds", null, 3, setOf(2)))
    @Test fun puzzleCrates() = show("puzzle-crates", puzzle("crates", null, 2), dark = true)
    @Test fun puzzleReader() = show("puzzle-reader", puzzle("reeds", 1, 1, reader = 1))
    @Test fun puzzleGuide() = show("puzzle-guide", puzzle("reeds", 0, 1, reader = 1))
    @Test fun puzzleEnd() = show("puzzle-end", puzzle("reeds", null, 99))
    @Test fun fightAlone() = show("fight-alone-word", GameState(screen = Screen.FIGHT, hero = fresh, counts = true, practice = io.github.abecedapo.tabiji.game.PracticeFight(generateSequence(Fight.start(3, listOf(world.loadout(fresh)))) { Fight.resolve(it, mapOf(0 to Fight.choicesFor(it, 0).first())).state }.first { it.intent is Intent.Heavy })))
    @Test fun mapSecond() = show("map-second", game(second("letters.crates", "market"), Screen.MAP))
    @Test fun journalSecond() = show("journal-second", game(second("letters.katakana", "market"), Screen.JOURNAL))

    // ---- Fishing, gathering, building, hunting

    private val wheel = world.content.quests.getValue("wheel").steps.map { it.id }
    private fun whole(vararg quests: String) = quests.flatMap { q -> listOf(Done("start.$q", sent = true)) + world.content.quests.getValue(q).steps.map { Done(it.id, sent = true) } }

    /** The hero in the third story, before [step], with everything opened. */
    private fun third(step: String, place: String, vararg extra: String) = later(9, place).copy(
        done = whole("boar", "letters", "herbs", "rod", "hunt", *extra) + Done("start.wheel", sent = true) + wheel.takeWhile { it != step }.map { Done(it, sent = true) },
        known = world.content.places.keys, xp = 2300, points = 0, coins = 240,
        learned = setOf("lesson.h1", "lesson.h2", "chapter.hiragana", "chapter.katakana", "chapter.being"), unlocked = setOf("gathering", "fishing", "hunting", "workshop"),
        bag = mapOf("remedy" to 3, "rod.oak_fine" to 1, "sickle" to 1, "hatchet" to 1, "bait.worm" to 5, "bait.berry" to 4, "scales" to 9, "fibre" to 4, "silk" to 1, "hide.wolf" to 2, "branch.oak" to 3, "resin" to 1, "fish.koi" to 2, "fish.medaka" to 3, "yomogi" to 3, "sage" to 2, "boots.hide_master" to 1, "shell.pearl" to 1),
        worn = mapOf(Slot.WEAPON to "sword.boarstone_fine", Slot.FEET to "boots.trail", Slot.BODY to "vest.scale", Slot.HEAD to "cap.scale", Slot.HANDS to "bracers.hide"),
        skills = mapOf(Skill.FISHING to 210, Skill.GATHERING to 90, Skill.CRAFTING to 55), foes = mapOf("boar" to 4, "wolf" to 1, "slime" to 0),
        catches = mapOf("fish.funa" to Catch(4, 27), "fish.koi" to Catch(2, 66), "fish.medaka" to Catch(9, 5), "fish.yamame" to Catch(1, 24)),
    )
    private val all = Study(lessons = teacher.lessons.lessons.map { it.id }.toSet())

    private fun cast(fish: String, seed: Long = 5) = world.content.fish.getValue(fish).let { f -> Cast(f.spots.first(), f, 31, seed, Angling.signals(seed, f.temper), Tackle(3, 4)) }
    private fun fishing(run: FishingRun, hero: Hero = third("wheel.end", "riverbank"), now: Moment = noon) = game(hero, Screen.FISHING, now).copy(fishing = run, study = all, calm = true)
    private fun line(fish: String, act: Act, turns: Int = 3): FishingRun {
        var l = cast(fish).hooked()
        var last: Pulled? = null
        while (l.turn < turns || l.act != act) { val h = Angling.best(l); last = Pulled(l.act, h); l = Angling.answer(l, h) }
        return FishingRun("willow", cast = cast(fish), line = l, pulled = last)
    }

    @Test fun riverOpen() = show("world-river-fishing", game(third("wheel.end", "riverbank")).with(all))
    @Test fun edgeNao() = show("world-edge-nao", game(third("wheel.end", "edge")).with(all))
    @Test fun mill() = show("world-mill", game(third("wheel.tools", "mill")).with(all))
    @Test fun millBench() = show("world-mill-bench", game(third("wheel.make", "mill")).with(all))
    @Test fun pond() = show("world-pond", game(third("wheel.fight", "pond")).with(all))
    @Test fun pondFriend() = show("world-pond-after", game(third("wheel.end", "pond").copy(choices = mapOf("wheel.choice" to "stay")), now = Moment(noon.millis + Moment.DAY / 4)).with(all))
    @Test fun lakeMaster() = show("world-lake-master", together(third("wheel.end", "lake", "jelly").let { it.copy(done = it.done + Done("start.master", sent = true)) }, "lake").with(all))
    @Test fun trailWolf() = show("world-trail-wolf", game(third("wheel.sota", "trail").let { h -> h.copy(done = h.done.filter { it.step != "hunt.wolf" && it.step != "hunt.back" }) }).with(all))
    @Test fun talkKiku() = show("talk-kiku", talk(game(third("wheel.tools", "mill")).with(all), "kiku"))
    @Test fun talkNao() = show("talk-nao", talk(game(third("wheel.end", "edge")).with(all), "nao", "nao.how"))
    @Test fun decideWheel() = show("decide-wheel", game(third("wheel.choice", "mill")).with(all))
    @Test fun mapThird() = show("map-third", game(third("wheel.end", "riverbank"), Screen.MAP))
    @Test fun unlocked() = show("news-unlocked", game(third("wheel.end", "square")).copy(newsId = 1, news = listOf(News.Unlocked("fishing"), News.Started("rod", null), News.Better(Skill.FISHING, 4))))

    @Test fun fishChoose() = show("fish-choose", fishing(FishingRun("willow", "bait.worm", told = "Too early. It was only trying, and now it is gone.")))
    @Test fun fishWait() = show("fish-wait", fishing(FishingRun("willow", cast = cast("fish.koi"), signal = cast("fish.koi").signals.indexOf(Signal.NIBBLE).coerceAtLeast(0))))
    @Test fun fishBite() = show("fish-bite", fishing(FishingRun("willow", cast = cast("fish.koi"), signal = cast("fish.koi").signals.size - 1), now = night))
    @Test fun fishRun() = show("fish-run", fishing(line("fish.koi", Act.RUN)))
    @Test fun fishRest() = show("fish-rest", fishing(line("fish.raigyo", Act.REST), fresh.copy(place = "riverbank")), dark = true)
    @Test fun fishLanded() = show("fish-landed", fishing(FishingRun("willow", cast = cast("fish.unagi"), line = cast("fish.unagi").hooked().copy(left = 0, end = LineEnd.LANDED))))
    @Test fun fishName() = show("fish-name", fishing(FishingRun("willow", news = listOf(News.First("fish.unagi"), News.Learned("unagi"), News.Experience(30)), question = Question("name", Ask.SIGN, "unagi", "うなぎ", "うなぎ", listOf("いわな", "うなぎ", "なまず", "やまめ"), "Eel"))))
    @Test fun haulAlone() = show("haul-alone", haul(null, 2))
    @Test fun haulHolds() = show("haul-holds", haul(0, 1))
    @Test fun haulWatches() = show("haul-watches", haul(1, 1))
    @Test fun haulEnd() = show("haul-end", haul(null, 99))

    private fun haul(seat: Int?, moves: Int): GameState {
        val master = world.content.masters.getValue("nushi").second
        val hero = third("wheel.end", "lake", "jelly").let { it.copy(done = it.done + Done("start.master", sent = true)) }
        val rounds = HaulRounds(master.temper)
        val cards = listOf(world.card(hero), world.card(zan))
        var state = rounds.start(4, if (seat == null) cards.take(1) else cards)
        val turns = mutableListOf<HaulTurn>()
        while (!state.over && turns.size < moves) turns += rounds.resolve(state, mapOf(state.holder to "${Angling.best(state.line).ordinal}")).also { state = it.state }
        val table = seat?.let { CoopView(SessionInfo("s", "K7RWQ2", 4, 2, it, "nushi"), true, listOf(Member(0, "Marcel", 0, cards[0]), Member(1, "Žan", 0, cards[1])), state, state.line.turn, state.over, state.checksum(), turns, null, listOf(state.holder), Trouble.NONE) }
        return (if (seat == null) game(hero, Screen.HAUL) else together(hero, "lake", Screen.HAUL))
            .copy(haul = HaulRun(master, state, "k", turns, seat ?: 0, table), counts = true, study = all, spoils = if (state.over) listOf(News.Experience(90), News.Got("scales", 6)) else emptyList())
    }

    private fun walk(place: String, walk: Walk, now: Moment = noon) = game(third("wheel.end", place).copy(seen = setOf("patch.edge.sage"), patches = mapOf("edge.sage" to Growth(1, now.day - 1))), Screen.GATHERING, now).copy(gathering = GatherRun(walk), study = all)
    @Test fun gatherOffers() = show("gather-offers", walk("edge", Walk("edge", 2, listOf("edge.yomogi", "edge.sage"), found = mapOf("berries" to 3, "sage" to 1), told = "Enough is left to grow back in two days.")))
    @Test fun gatherTwins() = show("gather-twins", walk("edge", Walk("edge", 1, listOf("edge.yomogi"), at = "edge.yomogi", rightFirst = false)))
    @Test fun gatherAmount() = show("gather-amount", walk("trail", Walk("trail", 3, emptyList(), at = "trail.mushroom", found = mapOf("branch.oak" to 2)), night))
    @Test fun gatherOver() = show("gather-over", walk("edge", Walk("edge", 4, emptyList(), found = mapOf("berries" to 3, "sage" to 1, "yomogi" to 2))))

    @Test fun benchList() = show("bench-list", game(third("wheel.end", "mill"), Screen.WORKSHOP).with(all))
    @Test fun benchDetails() = show("bench-details", game(third("wheel.end", "mill"), Screen.WORKSHOP).with(all)) { rule.onAllNodesWithText("Scale vest")[0].performScrollTo().performClick() }
    @Test fun benchWork() = show("bench-work", game(third("wheel.end", "mill").copy(work = Work("vest.scale", Quality.MASTER, 1, 2)), Screen.WORKSHOP).copy(bench = BenchRun(good = true)))
    @Test fun benchDone() = show("bench-done", game(third("wheel.end", "mill").let { it.copy(bag = it.bag + ("vest.scale_master" to 1)) }, Screen.WORKSHOP).copy(bench = BenchRun(true, "vest.scale_master", 1, listOf(News.Better(Skill.CRAFTING, 3), News.Experience(20)))))
    @Test fun bookFish() = show("book-fish", game(third("wheel.end", "mill"), Screen.BOOK).with(all))
    @Test fun bookBeasts() = show("book-beasts", game(third("wheel.end", "mill"), Screen.BOOK).with(all)) { rule.onNodeWithText("Enemies").performClick() }
    @Test fun bagFishing() = show("bag-fish", game(third("wheel.end", "mill"), Screen.BAG)) { rule.onNodeWithText("Carp").performScrollTo().performClick() }
    @Test fun bagQuality() = show("bag-quality", game(third("wheel.end", "mill"), Screen.BAG)) { rule.onNodeWithText("Master hide boots").performScrollTo().performClick() }

    /** Alone against [foe], until [stop]. */
    private fun alone(foe: String, seed: Long = 3, hero: Hero = third("wheel.fight", world.content.foes.getValue(foe).first.id), stop: (FightState) -> Boolean): GameState {
        var f = Fight.start(seed, listOf(world.loadout(hero)), Breed.of(foe))
        val results = mutableListOf<RoundResult>()
        while (!f.over && !stop(f)) f.intent.let { i -> Fight.resolve(f, mapOf(0 to if (i is Intent.Heavy) Choice.entries.first { it.braces == i.direction } else if (f.fighters[0].tied) Choice.BREAK else if (results.size % 2 == 0) Choice.ATTACK else Choice.GUARD)) }.let { results += it; f = it.state }
        return game(hero, Screen.FIGHT).copy(foe = foe, counts = true, practice = io.github.abecedapo.tabiji.game.PracticeFight(f, results), study = all)
    }
    @Test fun fightWolf() = show("fight-wolf", alone("wolf") { it.round == 3 })
    @Test fun fightSpider() = show("fight-spider", alone("spider", 5) { it.fighters[0].tied })
    @Test fun fightSlime() = show("fight-slime", alone("slime") { it.round == 2 })
    @Test fun fightCall() = show("fight-salamander-call", alone("salamander") { it.intent is Intent.Heavy })
    @Test fun fightCallNew() = show("fight-salamander-new", alone("salamander") { it.intent is Intent.Heavy }.copy(study = Study()), dark = true)

    @Test fun grammarSay() = show("being-say", lesson(page(teacher.startLesson(all, "g1", false, Random(1))) { it is Page.Say && it.signs.isNotEmpty() }))
    @Test fun grammarShow() = show("being-show", lesson(page(teacher.startLesson(all, "g4", false, Random(1))) { it is Page.Show }))
    @Test fun grammarMeaning() = show("being-meaning", lesson(page(teacher.startLesson(all, "g4", true, Random(1))) { it is Page.Asked && it.question.ask == Ask.MEANING }))
    @Test fun grammarWord() = show("being-word", lesson(page(teacher.startLesson(all, "g5", true, Random(4))) { it is Page.Asked && it.question.prompt.length > 30 }))
    @Test fun grammarGap() = show("being-gap", lesson(page(teacher.startLesson(all, "g4", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.GAP }))
    @Test fun grammarBuild() = show("being-build", lesson(page(teacher.startLesson(all, "g3", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.BUILD }))
    @Test fun grammarWrong() = show("being-wrong", lesson(page(teacher.startLesson(all, "g3", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.WORD }, wrong = true))
    @Test fun kanjiShow() = show("being-kanji", lesson(page(teacher.startLesson(all, "g6", false, Random(1))) { it is Page.Show }))
    @Test fun kanjiSound() = show("being-kanji-sound", lesson(page(teacher.startLesson(all, "g6", true, Random(3))) { it is Page.Asked && it.question.ask == Ask.SOUND }))
    @Test fun chartSentences() = show("being-chart", game(fresh, Screen.CHART).with(through(teacher.startLesson(through(teacher.startLesson(all, "g1", true, Random(1)), day - 3), "g6", true, Random(1)), day - 3))) {
        rule.onNodeWithText("Show another chapter").performClick(); rule.waitForIdle(); rule.onNodeWithText("It is, it is not").performClick(); rule.waitForIdle(); rule.onNodeWithContentDescription("魚, さかな, learned").performScrollTo().performClick()
    }

    // ---- The hill, the kitchen, the slope and the old mine

    private val hill = world.content.quests.getValue("hill").steps.map { it.id }

    /** The hero in the fourth story, before [step], with everything opened. */
    private fun fourth(step: String, place: String) = third("wheel.end", place).let { h ->
        h.copy(
            done = (h.done + whole("wheel", "soup", "tracks", "calls", "orders") + Done("start.hill", sent = true) + hill.takeWhile { it != step }.map { Done(it, sent = true) }).distinctBy { it.step },
            learned = h.learned + listOf("particles", "adjectives", "verbs", "places", "clauses").map { "chapter.$it" }, unlocked = world.content.unlocks.map { it.id }.toSet(), xp = 5200,
            bag = h.bag + mapOf("pick.old" to 1, "ore.iron" to 7, "ore.copper" to 5, "coal" to 6, "crystal" to 2, "meat" to 5, "fillet" to 4, "leek" to 3, "salt" to 4, "rice" to 3, "sage" to 3, "stew.meat_fine" to 1, "hide.deer" to 3, "sword.iron_fine" to 1, "sword.iron" to 1, "mail.iron_fine" to 1, "helm.copper" to 1),
            worn = mapOf(Slot.WEAPON to "sword.iron_fine", Slot.FEET to "boots.hide_fine", Slot.BODY to "mail.iron_fine", Slot.HEAD to "helm.copper", Slot.HANDS to "bracers.copper", Slot.TRINKET to "pendant.crystal_fine"),
            skills = h.skills + mapOf(Skill.MINING to 160, Skill.COOKING to 70, Skill.TRACKING to 90), beasts = mapOf("hare" to Sighting(3, 1), "deer" to Sighting(1, 0)),
            foes = h.foes + mapOf("spider" to 1, "salamander" to 2, "bats" to 3, "crab" to 1),
        )
    }

    /** Everything learned, with cards for the questions in a fight. */
    private val scholar: Study by lazy {
        val known = listOf("g1", "g2", "g6", "p1", "p2", "p3", "a1", "v1", "v2").fold(all) { s, l -> through(teacher.startLesson(s, l, true, Random(1)), day - 3) }
        listOf("いのしし", "かわ", "もり", "みぎ", "ひだり").fold(known) { s, w -> teacher.meet(s, w, day - 3) }
    }

    private fun wise(f: FightState, seat: Int): Choice {
        val i = f.intent
        val can = Fight.choicesFor(f, seat)
        return when {
            i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
            i == Intent.Seal -> Choice.SHIELD
            Choice.POTION in can && f.fighters[seat].hp * 3 < f.fighters[seat].maxHp -> Choice.POTION
            i == Intent.Harden && f.breed.bows -> Choice.GUARD
            f.faded || f.breed.chips > 0 && f.enemy.defense > 0 || i == Intent.Harden || f.fighters[seat].tied -> Choice.BREAK
            (f.breed.scatters || f.breed.trips > 0 || f.breed.feeds > 0) && i is Intent.Strike && i.seat == seat -> Choice.GUARD
            else -> Choice.ATTACK
        }
    }

    /** What somebody would do who knows the mine. */
    private fun careful(s: DelveState): Map<Int, String> = s.seats.associateWith { seat ->
        when {
            s.fight != null -> wise(s.fight!!, seat).wire
            s.lock != null -> "${s.lock!!.right}"
            s.here?.chamber == Chamber.TRAP -> "${Trap.valueOf(s.here!!.what).right}"
            s.here?.chamber == Chamber.VEIN -> if (s.digs < 2) "0" else "1"
            else -> "0"
        }
    }

    /** A way through the mine at the first moment that [stop] asks for, whatever seed it takes. */
    private fun mine(id: String = "deep", seat: Int? = null, lessons: Collection<String> = teacher.lessons.lessons.map { it.id }, moved: String? = null, stop: (DelveState) -> Boolean): GameState {
        val cave = world.content.cave(id)
        val hero = if (cave.id == "halls") sixth("fire.end", cave.place) else fourth(if (id == "gallery") "hill.gallery" else "hill.word", cave.place).copy(depth = 1)
        val cards = listOf(world.card(hero).copy(lessons = lessons.toList()), world.card(zan.copy(xp = 5000, worn = mapOf(Slot.WEAPON to "bow.boarstone", Slot.BODY to "mail.iron"))).copy(lessons = listOf("h1", "g1", "g2", "p1")))
        val rounds = DelveRounds(id)
        for (seed in 1L..600L) {
            var s = rounds.start(seed, if (seat == null) cards.take(1) else cards)
            val turns = mutableListOf<DelveTurn>()
            while (!s.over && !stop(s)) turns += rounds.resolve(s, careful(s)).also { s = it.state }
            if (!stop(s)) continue
            val table = seat?.let { CoopView(SessionInfo("s", "K7RWQ2", seed, 2, it, id), true, listOf(Member(0, "Marcel", 0, cards[0]), Member(1, "Žan", 0, cards[1])), s, s.turn, s.over, s.checksum(), turns, moved, s.seats - if (moved != null) setOf(it) else emptySet(), Trouble.NONE, autoGuardIn = 24) }
            return (if (seat == null) game(hero, Screen.DELVE) else together(hero, cave.place, Screen.DELVE)).copy(
                delve = DelveRun(id, s, "k", turns, seat ?: 0, table), counts = true, study = scholar,
                spoils = if (s.over && cave.id == "halls") listOf(News.Got("bronze.old", 6), News.Got("pearl.black", 1), News.Coins(84), News.Experience(260)) else if (s.over) listOf(News.Got("ore.iron", 4), News.Got("clay", 1), News.Coins(52), News.Experience(180)) else emptyList(),
            )
        }
        error("No seed for this")
    }

    private fun asking(state: GameState, choice: Choice): GameState {
        val q = if (state.fight!!.sign(state.fightSeat) && choice == Choice.SHIELD) teacher.seal(scholar, day, Random(4))!! else teacher.skill(scholar, choice, day, Random(4))!!
        return state.copy(asking = Asking(choice, q, state.fight!!.round, teacher.tiles(q)))
    }

    private fun shaft(vein: String, seed: Long, strokes: List<Stroke>, props: Int = 0): DigRun {
        val v = world.content.veins.getValue(vein).second
        var s = Digging.open(seed, v.rock, v.lodes.map { Lode(it.item, it.weight, it.from) }, 5)
        strokes.forEach { if (!s.over) s = Digging.stroke(s, it) }
        return DigRun(vein, s, if (s.over) listOf(News.Got("ore.iron", 2), News.Better(Skill.MINING, 5), News.Experience(12)) else emptyList())
    }

    private fun hunt(beast: String, moves: Int, end: Move? = null): HuntRun {
        val q = world.content.quarries.getValue(beast)
        for (seed in 1L..200L) {
            var s = Tracking.start(seed, q.beast, 4, 24, quiet = true)
            var last: Move? = null
            repeat(moves) { if (!s.over) { last = Tracking.best(s).let { b -> if (b == Move.SHOOT) (if (end == Move.LOOK) Move.STEP else Move.WAIT) else b }; s = Tracking.move(s, last!!) } }
            if (s.over || end == Move.LOOK && !s.near || end == Move.SHOOT && s.chance != io.github.abecedapo.tabiji.rules.Shot.CLEAN) continue
            if (end != null) s = Tracking.move(s, end.also { last = it })
            return HuntRun(Trail(q, 5, true), s, moved = last, news = if (end != null) listOf(News.Got("hide.deer", 1), News.Learned(q.word), News.Experience(20)) else emptyList())
        }
        error("No hunt like this")
    }

    private fun hillGame(place: String, screen: Screen = Screen.WORLD, step: String = "hill.end", now: Moment = noon) = game(fourth(step, place), screen, now).with(all)

    @Test fun mineheadFirst() = show("hill-minehead-first", hillGame("minehead", step = "hill.gallery"))
    @Test fun minehead() = show("hill-minehead", hillGame("minehead").let { it.copy(hero = it.hero!!.copy(depth = 1)) })
    @Test fun mineheadFriend() = show("hill-minehead-friend", together(fourth("hill.deep", "minehead"), "minehead").with(all))
    @Test fun slope() = show("hill-slope", hillGame("slope"))
    @Test fun inn() = show("hill-inn", hillGame("inn"))
    @Test fun forgeIron() = show("hill-forge", hillGame("forge"))
    @Test fun marketOrders() = show("hill-market", hillGame("market"))
    @Test fun decideHill() = show("hill-decide", hillGame("minehead", step = "hill.choice"))
    @Test fun mineCalled() = show("hill-called", together(fourth("hill.end", "square"), "minehead", call = "deep.2").with(all))
    @Test fun mapFourth() = show("hill-map", hillGame("inn", Screen.MAP))
    @Test fun talkIwa() = show("hill-iwa", talk(hillGame("minehead", step = "hill.door"), "iwa"))
    @Test fun unlockedSkill() = show("hill-news", hillGame("square").copy(newsId = 1, news = listOf(News.Unlocked("skill.word"), News.Unlocked("mining"), News.Better(Skill.MINING, 4))))

    @Test fun digVeins() = show("dig-veins", hillGame("minehead", Screen.DIGGING))
    @Test fun digStart() = show("dig-start", hillGame("minehead", Screen.DIGGING).copy(digging = shaft("grey", 3, listOf(Stroke.TAP))))
    @Test fun digDeep() = show("dig-deep", hillGame("minehead", Screen.DIGGING).copy(digging = shaft("grey", 3, List(5) { Stroke.SWING })), dark = true)
    @Test fun digOut() = show("dig-out", hillGame("minehead", Screen.DIGGING).copy(digging = shaft("red", 3, List(12) { Stroke.SWING })))
    @Test fun trackSigns() = show("track-signs", hillGame("slope", Screen.TRACKING).copy(hunt = HuntRun(Trail(world.content.quarries.getValue("deer"), 5, true))))
    @Test fun trackFar() = show("track-far", hillGame("slope", Screen.TRACKING).copy(hunt = hunt("deer", 0)))
    @Test fun trackNear() = show("track-near", hillGame("slope", Screen.TRACKING).copy(hunt = hunt("serow", 7)))
    @Test fun trackShot() = show("track-shot", hillGame("slope", Screen.TRACKING).copy(hunt = hunt("hare", 6, Move.SHOOT)))
    @Test fun trackLook() = show("track-look", hillGame("slope", Screen.TRACKING).copy(hunt = hunt("hare", 4, Move.LOOK)))
    @Test fun cookList() = show("cook-list", hillGame("inn", Screen.KITCHEN))
    @Test fun cookDish() = show("cook-dish", hillGame("inn", Screen.KITCHEN)) { rule.onNodeWithText("A pot for the evening").performScrollTo().performClick() }
    private fun kettle(vararg fires: Fire) = hillGame("inn", Screen.KITCHEN).let { g -> g.copy(hero = g.hero!!.copy(pot = Kettle("stew", "stew.meat", Quality.MASTER, 7, 3, fires.map { it.ordinal }))).let { it.copy(kitchen = KitchenRun(world.pot(it.hero!!.pot!!))) } }
    @Test fun cookFire() = show("cook-fire", kettle(Fire.MORE, Fire.LESS))
    @Test fun cookDone() = show("cook-done", kettle(Fire.MORE, Fire.MORE, Fire.LESS, Fire.SAME, Fire.LESS).let { it.copy(kitchen = it.kitchen.copy(made = "stew.meat_fine", count = 1, news = listOf(News.Better(Skill.COOKING, 3), News.Experience(20)))) })
    @Test fun orderList() = show("orders", hillGame("market", Screen.ORDERS))
    @Test fun forgeList() = show("forge-list", hillGame("forge", Screen.WORKSHOP))
    @Test fun forgeDetails() = show("forge-details", hillGame("forge", Screen.WORKSHOP)) { rule.onAllNodesWithText("Iron sword")[0].performScrollTo().performClick() }
    @Test fun bookAnimals() = show("book-animals", hillGame("slope", Screen.BOOK)) { rule.onNodeWithText("Animals").performClick() }
    @Test fun bagTrait() = show("bag-trait", hillGame("forge", Screen.BAG)) { rule.onNodeWithText("Iron sword").performScrollTo().performClick() }

    @Test fun mineRules() = show("mine-rules", mine("deep.2") { true }.let { it.copy(delve = it.delve!!.copy(entered = false)) })
    @Test fun mineFight() = show("mine-fight", mine { it.fight?.breed?.id == "bats" && it.fight!!.round == 2 })
    @Test fun mineDoors() = show("mine-doors", mine { it.doors.size == 2 && it.at == 1 })
    @Test fun mineDoorsPair() = show("mine-doors-pair", mine(seat = 0, moved = "1") { it.doors.size == 2 && it.at == 1 })
    @Test fun mineLock() = show("mine-lock", mine { s -> s.lock?.stones?.map { it.colour }?.distinct()?.size == 2 })
    @Test fun mineLockPlain() = show("mine-lock-plain", mine(lessons = listOf("h1", "h2")) { it.lock != null }.with(learner), dark = true)
    @Test fun mineLockReads() = show("mine-lock-reads", mine(seat = 0) { it.lock?.reader == 0 })
    @Test fun mineLockHands() = show("mine-lock-hands", mine(seat = 0) { it.lock?.hands == 0 })
    @Test fun mineTrap() = show("mine-trap", mine { it.here?.chamber == Chamber.TRAP })
    @Test fun mineHoard() = show("mine-hoard", mine { it.here?.chamber == Chamber.HOARD })
    @Test fun mineVein() = show("mine-vein", mine { it.here?.chamber == Chamber.VEIN && it.digs == 2 })
    @Test fun mineCamp() = show("mine-camp", mine(seat = 1) { it.here?.chamber == Chamber.CAMP })
    @Test fun mineGuardian() = show("mine-guardian", mine { it.fight?.breed?.phase == 1 && it.here?.chamber == Chamber.BOSS && it.fight!!.round == 3 })
    @Test fun mineSeal() = show("mine-seal", mine { it.fight?.intent == Intent.Seal && it.fight!!.breed.phase == 2 })
    @Test fun mineSealAsked() = show("mine-seal-asked", asking(mine { it.fight?.intent == Intent.Seal }, Choice.SHIELD))
    @Test fun mineEnd() = show("mine-end", mine { it.over && it.end == DelveEnd.CLEARED })
    @Test fun mineFell() = show("mine-fell", mine { it.over && it.end == DelveEnd.CLEARED }.let { g -> g.copy(delve = g.delve!!.let { d -> d.copy(turns = emptyList(), state = d.state.copy(end = DelveEnd.FELL, party = d.state.party.map { p -> p.copy(loadout = p.loadout.copy(defense = 22, potions = 0)) })) }) })
    @Test fun mineLeaving() = show("mine-leaving", mine { it.doors.isNotEmpty() && it.loot.size > 3 }.let { it.copy(delve = it.delve!!.copy(leaving = true)) })

    /** Somebody is about to be hit and has enough focus for everything. */
    private fun skilled() = (1L..99L).firstNotNullOf { seed -> alone("salamander", seed, fourth("hill.end", "pond")) { it.round >= 3 && it.intent is Intent.Strike && it.fighters[0].focus >= 4 }.takeIf { !it.fight!!.over } }.with(scholar)
    @Test fun skills() = show("skill-row", skilled())
    @Test fun skillsHelp() = show("skill-help", skilled().copy(help = true))
    @Test fun skillWord() = show("skill-word", asking(skilled(), Choice.WORD))
    @Test fun skillShield() = show("skill-shield", asking(skilled(), Choice.SHIELD))
    @Test fun skillCounter() = show("skill-counter", asking(skilled(), Choice.COUNTER), dark = true)
    @Test fun skillSpell() = show("skill-spell", asking(skilled(), Choice.SPELL))
    @Test fun skillTold() = show("skill-told", skilled().copy(told = teacher.answered(scholar, asking(skilled(), Choice.COUNTER).asking!!.question, "x", day).second))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallSkills() {
        show("small-skill", skilled())
        for (label in listOf("Attack", "Break", "Guard", "Word", "Spell")) rule.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallSpell() {
        show("small-skill-spell", asking(skilled(), Choice.SPELL))
        rule.onNodeWithText("Let it be").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowSkills() {
        show("narrow-skill", skilled())
        rule.onNodeWithText("Spell").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowLock() {
        show("narrow-lock", mine(lessons = teacher.lessons.lessons.map { it.id }.filter { it !in setOf("o2", "c2") }) { s -> s.lock?.stones?.any { it.large } == true })
        rule.onNodeWithText("Press the stone", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingTaming() = show("lying-taming", taming(2))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingGarden() = show("lying-garden", valley("home", Screen.HOUSE).let { it.copy(hero = it.hero!!.grown()) })

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallGarden() = show("small-garden", valley("home", Screen.HOUSE).let { it.copy(hero = it.hero!!.grown()) })

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallTaming() = show("small-taming", taming(1))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun hugePets() = show("huge-pets", valley("home", Screen.PETS))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun hugeTaming() = show("huge-taming", taming(1))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingSkills() = show("lying-skill", asking(skilled(), Choice.SHIELD))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingDig() = show("lying-dig", hillGame("minehead", Screen.DIGGING).copy(digging = shaft("grey", 3, List(3) { Stroke.SWING })))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeKitchen() {
        show("large-cook", kettle(Fire.MORE, Fire.LESS))
        rule.onNodeWithText("Less fire").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeTrack() {
        show("large-track", hillGame("slope", Screen.TRACKING).copy(hunt = hunt("serow", 5)))
        rule.onNodeWithText("Go round").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h3600dp-xhdpi")
    fun heroFourth() = show("long-hero-fourth", hillGame("forge", Screen.HERO))

    @Test
    @Config(qualifiers = "w411dp-h5200dp-xhdpi")
    fun learnFourth() = show("long-learn-fourth", game(fourth("hill.verbs", "school"), Screen.LEARN).with(all.copy(lessons = all.lessons.filter { it[0] in "hkgpa" }.toSet(), exams = listOf("hiragana", "katakana", "being", "particles").associateWith { io.github.abecedapo.tabiji.learn.ExamRecord(Standing.MASTERED, 94) })))

    @Test fun grammarParticle() = show("grammar-particle", lesson(page(teacher.startLesson(all, "p1", true, Random(3))) { it is Page.Asked && it.question.ask == Ask.GAP }))
    @Test fun grammarSentence() = show("grammar-build", lesson(page(teacher.startLesson(all, "c2", true, Random(3))) { it is Page.Asked && it.question.ask == Ask.BUILD })) { rule.onAllNodesWithText("Check").fetchSemanticsNodes() }
    @Test fun grammarVerb() = show("grammar-say", lesson(page(teacher.startLesson(all, "v2", false, Random(1))) { it is Page.Say && it.signs.isNotEmpty() }))

    @Test
    @Config(qualifiers = "w411dp-h2600dp-xhdpi")
    fun learnThird() = show("long-learn-third", game(third("wheel.being", "school"), Screen.LEARN).with(all.copy(lessons = all.lessons - setOf("g3", "g4", "g5", "g6"), exams = mapOf("hiragana" to io.github.abecedapo.tabiji.learn.ExamRecord(Standing.MASTERED, 96), "katakana" to io.github.abecedapo.tabiji.learn.ExamRecord(Standing.COMPLETED, 88)))))

    @Test
    @Config(qualifiers = "w411dp-h2900dp-xhdpi")
    fun heroThird() = show("long-hero-third", game(third("wheel.end", "mill"), Screen.HERO))

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowFishing() {
        show("narrow-fish", fishing(line("fish.koi", Act.SHAKE)))
        rule.onNodeWithText("Give line").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeBench() {
        show("large-bench", game(third("wheel.end", "mill").copy(work = Work("vest.scale", Quality.FINE, 1, 1)), Screen.WORKSHOP))
        rule.onNodeWithText("Bold hand").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeGather() = show("large-gather", walk("edge", Walk("edge", 1, listOf("edge.yomogi"), at = "edge.yomogi", rightFirst = true)))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingFishing() = show("lying-fish", fishing(line("fish.koi", Act.RUN)))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingHaul() = show("lying-haul", haul(0, 1))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingGathering() = show("lying-gather", walk("edge", Walk("edge", 1, listOf("edge.yomogi"), at = "edge.yomogi", rightFirst = false)))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallCall() = show("small-call", alone("salamander") { it.intent is Intent.Heavy })

    @Test
    @Config(qualifiers = "w411dp-h2000dp-xhdpi")
    fun learnAll() = show("long-learn", learningFriend.with(learner).copy(timer = StudyTimer(25, noon.millis + 12 * 60_000, true, 0)))

    @Test
    @Config(qualifiers = "w411dp-h1700dp-xhdpi")
    fun chartAll() = show("long-chart", game(fresh, Screen.CHART).with(learner))

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowLesson() = show("narrow-lesson", lesson(page(teacher.startLesson(learner, "h3", true, Random(2))) { it is Page.Asked && it.question.card == "ぬ" }, wrong = true))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeLearn() = show("large-learn", game(fresh, Screen.LEARN).with(learner))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largePuzzle() {
        show("large-puzzle", puzzle("reeds", null, 1))
        rule.onNodeWithText(puzzle("reeds", null, 1).puzzle!!.state.junction.signs.last()).performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeChart() = show("large-chart", game(fresh, Screen.CHART).with(learner))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingLesson() = show("lying-lesson", lesson(page(teacher.startLesson(Study(), "h1", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.SOUND }))

    @Test fun lobby() = show("lobby", shared(0) { true }.copy(screen = Screen.LOBBY, hero = paired(later(4, "clearing")), counts = true))
    @Test fun join() = show("join", GameState(screen = Screen.JOIN, online = true, hero = fresh, problem = "Nothing has this code. Check it, or ask for a new one."))
    @Test fun firstRound() = show("fight-first", shared(0) { true })
    @Test fun heavyWord() = show("fight-word", shared(wordSeat(), stop = heavy))
    @Test fun heavyMeaning() = show("fight-meaning", shared(1 - wordSeat(), stop = heavy))
    @Test fun heavyDark() = show("fight-meaning-dark", shared(1 - wordSeat(), stop = heavy), dark = true)
    @Test fun ending() = show("fight-end", shared(0) { false }.copy(counts = true, spoils = listOf(News.Experience(60), News.Got("shard.boarstone", 1), News.Stepped("boar.fight", null))))
    @Test fun explained() = show("fight-help", shared(0) { true }.copy(help = true))
    @Test fun drawings() = show("drawings", GameState(screen = Screen.DRAWINGS))

    // ---- Training, the book, listening, and cards from another app

    /** Somebody who has finished everything but the last two chapters, with some things that went wrong. */
    private val reader: Study by lazy {
        var s = scholar.copy(exams = scholar.exams - "amounts" - "letters", lessons = scholar.lessons.filterNot { it in (16..26).map { n -> "x$n" } }.toSet())
        s = through(teacher.startReview(s, day - 1, Random(3)), day - 1) { it % 4 != 1 }
        s = through(teacher.startStory(s, "r1", Random(1)), day - 6)
        s = through(teacher.startStory(s, "r2", Random(1)), day - 4) { it != 1 }
        s = through(teacher.startListening(s, day - 3, Random(1))!!, day - 3) { it % 5 != 2 }
        s.copy(trials = s.trials + List(4) { Trial("g:に", "g:で") }, trained = mapOf(day - 1 to 3, day to 1))
    }
    private val strong get() = later(9, "school").copy(xp = 9000, points = 0, practice = mapOf(Attribute.WISDOM to 260, Attribute.DEFENSE to 95, Attribute.INTELLIGENCE to 170, Attribute.AGILITY to 390), schooled = mapOf(Attribute.WISDOM to 3, Attribute.DEFENSE to 1, Attribute.INTELLIGENCE to 2, Attribute.AGILITY to 3), days = mapOf("practice.agility" to day), wins = mapOf("practice.agility" to 30))
    private val tutor = Tutor(teacher)
    private fun planned(study: Study, vararg done: Int) = study.copy(plan = tutor.plan(study, day, true).copy(done = done.toSet()))
    private fun learning(study: Study, screen: Screen = Screen.LEARN) = game(strong, screen).copy(study = study, voice = VoiceState.READY)

    @Test fun training() = show("training", learning(planned(reader, 0)))
    @Test fun trainingNew() = show("training-new", game(fresh, Screen.LEARN).copy(study = planned(Study()), voice = VoiceState.READY))
    @Test fun trainingDone() = show("training-done", learning(planned(reader, 0, 1, 2).copy(trained = mapOf(day to 3, day - 1 to 3) + (0L..2L).associate { teacher.monday(day) + it to 3 })), dark = true)
    @Test fun known() = show("known", learning(reader, Screen.KNOWN))
    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun knownAll() = show("long-known", learning(reader, Screen.KNOWN))
    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun learnLong() = show("long-training", learning(planned(reader, 0)))
    @Test fun knownNew() { speaks = Quiet(VoiceState.MISSING); show("known-new", game(fresh, Screen.KNOWN).copy(voice = VoiceState.MISSING)) { rule.onNodeWithText("Listening").performScrollTo() } }
    @Test fun pages() = show("pages", learning(reader, Screen.PAGES))
    @Test fun pageRead() = show("page-read", learning(teacher.startStory(reader, "r8", Random(1)), Screen.LESSON)) { rule.onNodeWithText("てらで", substring = true).performScrollTo().performClick() }
    @Test fun pageAsked() = show("page-asked", learning(page(teacher.startStory(reader, "r8", Random(1))) { it is Page.Asked }, Screen.LESSON))
    @Test fun pageAgain() = show("page-again", learning(page(teacher.startStory(reader, "r8", Random(1))) { it is Page.Asked }.let { s -> teacher.answer(s, (s.running!!.page as Page.Asked).question.options.first { o -> o != (s.running!!.page as Page.Asked).question.right }, 3, day, Random(1)) }, Screen.LESSON), dark = true) { rule.onNodeWithText("Look at the page again").performScrollTo().performClick() }
    @Test fun heard() = show("heard", learning(teacher.startListening(reader, day, Random(5))!!, Screen.LESSON))
    @Test fun heardWrong() = show("heard-wrong", learning(teacher.startListening(reader, day, Random(5))!!.let { s -> teacher.answer(s, (s.running!!.page as Page.Asked).question.let { q -> q.options.first { it != q.right } }, 3, day, Random(1)) }, Screen.LESSON))
    @Test fun heardSilent() { speaks = Quiet(VoiceState.MISSING); show("heard-silent", learning(teacher.startListening(reader, day, Random(5))!!, Screen.LESSON)) }
    @Test fun job() = show("world-job", game(strong.copy(known = world.content.places.keys)).copy(study = reader)) { rule.onNodeWithText("Help out").performScrollTo() }
    @Test fun jobJournal() = show("journal-job", game(strong.copy(known = world.content.places.keys), Screen.JOURNAL).copy(study = reader)) { rule.onNodeWithText("Small jobs", substring = true).performScrollTo() }
    @Test fun trained() = show("result-training", learning(reader, Screen.RESULT).copy(ended = Ended(QuizKind.DRILL, "task.1", "Two that look for a fight", 100, 10, 0), earned = listOf(News.Schooled(Attribute.INTELLIGENCE, 7), News.Experience(10), News.Coins(12))))
    @Test fun heroSchooled() = show("hero-schooled", game(strong, Screen.HERO))
    @Test fun bookQuest() = show("talk-book", talk(game(strong.copy(place = "museum", known = world.content.places.keys, done = world.content.quests.values.filter { it.id != "book" }.flatMap { q -> listOf(Done("start.${q.id}")) + q.steps.map { Done(it.id) } })), "aya"))
    private val written = { f: FightState -> f.sign(0) && f.intent is Intent.Strike }
    private fun signed(seed: Long = 5): GameState = generateSequence(seed) { it + 1 }.map { n ->
        var f = Fight.start(n, listOf(world.loadout(strong).copy(signs = true)), Breed.of("wolf")); val before = f
        while (!f.over && !written(f)) f = Fight.resolve(f, mapOf(0 to Fight.choicesFor(f, 0).first())).state
        f to before
    }.first { !it.first.over }.let { (f, _) -> GameState(screen = Screen.FIGHT, hero = strong, counts = true, foe = "wolf", study = scholar, now = noon, practice = io.github.abecedapo.tabiji.game.PracticeFight(f)) }
    @Test fun fightSign() = show("fight-sign", signed())
    @Test fun fightSignAsked() = show("fight-sign-asked", asking(signed(), Choice.SHIELD))
    @Test fun specialShow() = show("special-show", lesson(page(teacher.startLesson(reader, "x12", false, Random(1))) { it is Page.Show }))
    @Test fun specialGap() = show("special-ask", lesson(page(teacher.startLesson(reader, "x16", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.BUILD }))
    @Test fun chartSpecial() = show("special-chart", learning(reader, Screen.CHART)) { rule.onNodeWithText("Show another chapter").performClick(); rule.onNodeWithText("Best manners, and accidents").performScrollTo().performClick() }
    @Test fun chartPicking() = show("chart-picking", learning(reader, Screen.CHART)) { rule.onNodeWithText("Show another chapter").performClick() }
    @Test @Config(qualifiers = "w891dp-h411dp-xhdpi") fun lowPage() = show("low-page", learning(page(teacher.startStory(reader, "r8", Random(1))) { it is Page.Asked }, Screen.LESSON))
    @Test @Config(qualifiers = "w891dp-h411dp-xhdpi") fun lowBuild() = show("low-build", lesson(page(teacher.startLesson(reader, "x16", true, Random(2))) { it is Page.Asked && it.question.ask == Ask.BUILD }))

    private val vocabulary = AnkiDeck(1, "Core 2k::Vocabulary", 2, 31, 20)
    private val decks = listOf(vocabulary, AnkiDeck(2, "Kaishi 1.5k", 0, 12, 10), AnkiDeck(3, "Biology::Cells", 0, 4, 0))
    private val chosen = Decks(listOf(DeckChoice(1, "Core 2k::Vocabulary", Branch.VOCABULARY), DeckChoice(2, "Kaishi 1.5k", Branch.VOCABULARY, active = false)))
    private fun cards(table: CardTable) = learning(reader.copy(decks = chosen, carded = Tally(day, setOf("1", "2", "3"))), Screen.CARDS).copy(cards = table)
    private val turned = CardTable(AnkiAccess.READY, decks, running = true, queue = List(7) { Drawn(chosen.chosen[0], AnkiCard(it.toLong(), 0, "経験", "けいけん\nexperience\n新しい経験をした。\nI had a new experience.", listOf("<10m", "2d", "6d", "14d"))) })
    @Test fun cardsNone() = show("cards-none", learning(reader, Screen.CARDS).copy(cards = CardTable(AnkiAccess.NOT_FOUND)))
    @Test fun cardsAsk() = show("cards-permission", learning(reader, Screen.CARDS).copy(cards = CardTable(AnkiAccess.NEEDS_PERMISSION)))
    @Test fun cardsDecks() = show("cards-decks", cards(CardTable(AnkiAccess.READY, decks, outside = 12, earned = listOf(News.Experience(5)))))
    @Test @Config(qualifiers = "w411dp-h1500dp-xhdpi") fun cardsDecksAll() = show("long-cards", cards(CardTable(AnkiAccess.READY, decks)))
    @Test fun cardsFront() = show("cards-front", cards(turned))
    @Test fun cardsBack() = show("cards-back", cards(turned.copy(open = true)))
    @Test fun cardsBackDark() = show("cards-back-dark", cards(turned.copy(open = true, problem = "AnkiDroid no longer knows this card. It was left out.")), dark = true)
    @Test fun cardsEnd() = show("cards-end", cards(CardTable(AnkiAccess.READY, decks, running = true, answered = 15, counted = 12, quick = 3, earned = listOf(News.Experience(5), News.Schooled(Attribute.AGILITY, 6)))))
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun smallCards() = show("small-cards", cards(turned.copy(open = true)))
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun smallHeard() = show("small-heard", learning(teacher.startListening(reader, day, Random(5))!!, Screen.LESSON))
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun smallSign() = show("small-fight-sign", signed())
    @Test @Config(qualifiers = "w891dp-h411dp-xhdpi") fun lowCards() = show("low-cards", cards(turned.copy(open = true)))
    @Test @Config(qualifiers = "w891dp-h411dp-xhdpi") fun lowHeard() = show("low-heard", learning(teacher.startListening(reader, day, Random(5))!!, Screen.LESSON))
    @Test @Config(fontScale = 1.8f) fun largeTraining() = show("large-training", learning(planned(reader, 0)))
    @Test @Config(fontScale = 1.8f) fun largeCards() = show("large-cards", cards(turned.copy(open = true)))
    @Test @Config(fontScale = 1.8f) fun largePage() = show("large-page", learning(teacher.startStory(reader, "r8", Random(1)), Screen.LESSON)) { rule.onNodeWithText("てらで", substring = true).performScrollTo().performClick() }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-xhdpi")
    fun heroAll() = show("long-hero", game(later(4, "square"), Screen.HERO))

    @Test
    @Config(qualifiers = "w411dp-h2300dp-xhdpi")
    fun createAll() = show("long-create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallWorld() = show("small-world", together(later(4, "clearing"), "clearing"))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallTalk() = show("small-talk", talk(game(later(6, "square")), "haru", "haru.advice2"))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallCreate() = show("small-create", GameState(screen = Screen.CREATE, name = "Marcel", online = true))

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowTalk() {
        show("narrow-talk", talk(game(fresh), "haru"))
        rule.onNodeWithText("Nice to meet you, Haru.").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun narrowMap() = show("narrow-map", together(later(4, "square"), "clearing", Screen.MAP))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeWorld() {
        show("large-world", together(later(4, "clearing"), "clearing"))
        rule.onNodeWithText("Fight together").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeBag() = show("large-bag", together(later(4, "square"), "square", Screen.BAG)) { rule.onNodeWithText("Green hood").performClick() }

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingWorld() = show("lying-world", talk(together(later(4, "square"), "square"), "haru"))

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun ordinarySmallPhone() {
        show("small-word", shared(wordSeat(), stop = heavy))
        for (label in listOf("Left", "Above", "Right", "Break", "Guard", "Only you see it")) rule.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h5200dp-mdpi")
    fun allDrawings() = show("drawings-all", GameState(screen = Screen.DRAWINGS))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingPhone() = show("lying-word", shared(wordSeat(), stop = heavy))

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun veryLargeText() {
        show("large-text", shared(wordSeat(), stop = heavy))
        rule.onNodeWithText("Guard").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallPhoneLargeText() {
        val state = shared(wordSeat(), stop = heavy)
        show("small-heavy", state)
        val word = (state.coop!!.fight.intent as Intent.Heavy).direction.japanese
        rule.onNodeWithText(word).assertIsDisplayed()
    }

    /** With the time limit switched on: the float moves by itself, and a bite has to be answered. */
    @Test
    fun `fishing works with taps and the clock`() {
        val memory = FakeMemory("Marcel").also { it.write(io.github.abecedapo.tabiji.game.Memory.HERO, Saves.write(third("wheel.end", "riverbank"))) }
        val controller = Controller(memory, null, CoroutineScope(Dispatchers.Main), Dispatchers.Main, world) { 7L }
        rule.setContent {
            val state by controller.state.collectAsState()
            TabijiTheme(GameFont) { TabijiScreens(state, controller, art(), phone) }
        }
        fun tap(text: String) = rule.onNodeWithText(text).performScrollTo().performClick()
        tap("Fish here")
        // Whoever does nothing loses the bait, and only that.
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        tap("Cast the line")
        rule.mainClock.advanceTimeBy(60_000)
        rule.onNodeWithText("Too late. It took the bait and left.").assertExists()
        for (attempt in 1..3) {
            tap("Cast the line")
            while (controller.state.value.fishing!!.shown != Signal.BITE) rule.mainClock.advanceTimeBy(100)
            repeat(2) { rule.mainClock.advanceTimeByFrame() }
            rule.onNodeWithText("The float goes under!").assertExists()
            tap("Pull the hook")
            rule.mainClock.advanceTimeByFrame()
            while (controller.state.value.fishing!!.line?.over == false) {
                tap(when (Angling.best(controller.state.value.fishing!!.line!!)) { io.github.abecedapo.tabiji.rules.Hand.PULL -> "Pull"; io.github.abecedapo.tabiji.rules.Hand.HOLD -> "Hold"; else -> "Give line" })
                rule.mainClock.advanceTimeByFrame()
            }
            if (controller.state.value.fishing!!.landed) break
        }
        val fish = controller.state.value.fishing!!.cast!!.fish.id
        val before = controller.state.value.hero!!.count(fish)
        tap("Keep it")
        rule.mainClock.advanceTimeByFrame()
        assertEquals(before + 1, controller.state.value.hero!!.count(fish))
    }

    // ---- The valley

    /** The hero in the fifth story, before [step], with a house, a garden and two animals. */
    private fun fifth(step: String, place: String, vararg rooms: String): Hero = fourth("hill.end", place).let { h ->
        val empty = world.content.quests.getValue("empty").steps.map { it.id }
        h.copy(
            done = (h.done + whole("hill", "ride", "trade", "paper", "bow") + listOf("empty", "paws", "roof").map { Done("start.$it", sent = true) } + empty.takeWhile { it != step }.map { Done(it, sent = true) } + Done("paws.hana", sent = true)).distinctBy { it.step },
            learned = h.learned + "chapter.polite", known = world.content.places.keys, coins = 412, xp = 7200,
            bag = h.bag + mapOf("bamboo" to 6, "branch.oak" to 12, "fibre" to 9, "resin" to 5, "paper" to 3, "cucumber" to 2, "tea.leaf" to 4, "leek" to 3, "goods.miso" to 3, "daruma" to 1, "cup.two" to 1, "coal" to 5, "plum" to 4),
            marks = rooms.map { Done("room.$it", if (it == "hearth") "Žan" else null, true) } + listOf("ore.iron", "coal", "salt", "fish.ayu", "fish.koi", "sage", "feather").mapIndexed { i, s -> Done("gave.$s", if (i % 3 == 0) "Žan" else null, true) },
            chest = mapOf("ore.copper" to 14, "hide.wolf" to 5, "silk" to 3, "scales" to 20, "sword.boarstone" to 1), shelf = listOf("fox.wood"),
            pets = mapOf("cat" to Mate("Tama", 300, noon.millis), "dog" to Mate("Kuma", 60, noon.millis, coat = "cream")), pet = "cat",
        )
    }

    private fun valley(place: String, screen: Screen = Screen.WORLD, step: String = "empty.end", now: Moment = noon, vararg rooms: String = arrayOf("garden", "hearth", "shelf", "yard")) = game(fifth(step, place, *rooms), screen, now).with(all)
    private val evening = Moment(400_000L * Moment.DAY + Moment.DAY / 2 + 1)
    private fun Hero.grown() = copy(marks = marks + listOf(Done("plant.0.${noon.millis / 3_600_000 - 9}.cucumber", null, true), Done("plant.1.${noon.millis / 3_600_000 - 5}.rice", "Žan", true), Done("plant.2.${noon.millis / 3_600_000}.leek", null, true)))

    @Test fun valleyRoad() = show("valley-road", valley("valley"))
    @Test fun lanternStreet() = show("valley-street", valley("street", now = evening).let { it.copy(hero = it.hero!!.copy(pets = mapOf("dog" to Mate("Kuma", 60)), pet = "dog")) })
    @Test fun paperHouse() = show("valley-museum", valley("museum"))
    @Test fun plumHouse() = show("valley-house", valley("home").let { it.copy(hero = it.hero!!.grown()) })
    @Test fun plumHouseFirst() = show("valley-house-first", valley("home", step = "empty.umbrella"))
    @Test fun bambooGrove() = show("valley-grove", valley("grove"))
    @Test fun kappaBrook() = show("valley-brook", valley("brook"))
    @Test fun mapValley() = show("valley-map", valley("street", Screen.MAP))
    @Test fun talkSetsu() = show("valley-setsu", talk(valley("street", step = "empty.ask"), "setsu"))
    @Test fun talkLetter() = show("valley-letter", talk(valley("street", step = "empty.letter"), "setsu"), dark = true)
    @Test fun talkKappa() = show("valley-kappa", talk(valley("brook").let { g -> g.copy(hero = g.hero!!.copy(done = g.hero!!.done.filter { it.step != "bow.peace" })) }, "kappa.calm"))
    @Test fun decideSign() = show("valley-decide", valley("street", step = "empty.choice"))
    @Test fun metTanuki() = show("road-tanuki", talk(valley("valley"), "road.tanuki", "road.tanuki.first"))
    @Test fun metGirl() = show("road-girl", talk(valley("square"), "road.child", "road.child.first"))
    @Test fun metPost() = show("road-post", talk(valley("trail"), "road.post", "road.post.first"))
    @Test fun marketJun() = show("valley-jun", talk(game(fourth("none", "market").let { h -> h.copy(done = h.done + Done("start.empty")) }).with(all), "jun.market"))
    @Test fun yearEnd() = show("festival-yearend", talk(valley("school", now = Moment(1_798_542_000_000L)), "fest.yearend"))
    @Test fun setsubun() = show("festival-setsubun", valley("school", now = Moment(1_801_652_400_000L)))

    @Test fun houseRooms() = show("house-rooms", valley("home", Screen.HOUSE))
    @Test fun houseShared() = show("house-shared", together(fifth("empty.end", "home", "garden", "hearth", "bench", "shelf", "yard", "study", "bath"), "home", Screen.HOUSE).with(all), dark = true)
    @Test fun houseGarden() = show("house-garden", valley("home", Screen.HOUSE).let { it.copy(hero = it.hero!!.grown()) })
    @Test fun houseChest() = show("house-chest", valley("home", Screen.HOUSE)) { rule.onAllNodesWithText("Chest")[0].performClick() }
    @Test fun houseAlcove() = show("house-alcove", valley("home", Screen.HOUSE)) { rule.onAllNodesWithText("Alcove")[0].performClick() }
    @Test fun houseKitchen() = show("house-kitchen", valley("home", Screen.KITCHEN))
    @Test fun museumRooms() = show("museum-rooms", valley("museum", Screen.MUSEUM))
    @Test fun petsList() = show("pets-list", valley("grove", Screen.PETS))
    @Test fun petsFood() = show("pets-food", valley("home", Screen.PETS)) { rule.onAllNodesWithText("Feed")[0].performScrollTo().performClick() }
    @Test fun petsName() = show("pets-name", valley("home", Screen.PETS)) { rule.onAllNodesWithText("Name and coat")[0].performScrollTo().performClick() }
    @Test fun petsNone() = show("pets-none", valley("grove", Screen.PETS).let { it.copy(hero = it.hero!!.copy(pets = emptyMap(), pet = null)) }, dark = true)
    private fun taming(stop: Int, wrong: Int = -1, place: String = "grove", pet: String = "fox"): GameState {
        var t = Taming.start(3, 0, true)
        var did: Patience? = null
        repeat(stop) { i -> if (!t.over) { did = if (i == wrong) Patience.entries.first { it != t.mood!!.right } else t.mood!!.right; t = t.answer(did!!) } }
        return valley(place, Screen.TAMING, now = Moment(noon.millis - Moment.DAY / 4)).copy(taming = TameRun(pet, t, did, if (t.over) listOf(News.Tamed(pet), News.Learned("kitsune"), News.Experience(60)) else emptyList()))
    }
    @Test fun tameBait() = show("tame-bait", valley("grove", Screen.TAMING, now = Moment(noon.millis - Moment.DAY / 4)).copy(taming = TameRun("fox")))
    @Test fun tameSign() = show("tame-sign", taming(1))
    @Test fun tameWrong() = show("tame-wrong", taming(3, wrong = 2))
    @Test fun tameWon() = show("tame-won", taming(6))

    private fun spirit(id: String, rounds: Int): GameState {
        val h = fifth("empty.umbrella", if (id == "kappa") "brook" else "home")
        val rs = mutableListOf<RoundResult>()
        var f = Fight.start(4, listOf(world.loadout(h)), Breed.of(id))
        repeat(rounds) { if (!f.over) Fight.resolve(f, mapOf(0 to if (id == "kappa" && f.intent == Intent.Harden) Choice.GUARD else wise(f, 0))).let { rs += it; f = it.state } }
        return game(h, Screen.FIGHT).copy(foe = id, counts = true, study = scholar, practice = PracticeFight(f, rs))
    }
    @Test fun fightUmbrella() = show("fight-umbrella", spirit("umbrella", 2))
    @Test fun fightKappa() = show("fight-kappa", spirit("kappa", 2))
    @Test fun bagGoods() = show("bag-goods", valley("market", Screen.BAG)) { rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction()).performScrollToNode(androidx.compose.ui.test.hasText("Riverside miso")); rule.onNodeWithText("Riverside miso").performClick() }

    // ---- The coast, the temple and the wilds

    private val coastal = world.content.quests.getValue("lantern").steps.map { it.id }
    private val ashen = world.content.quests.getValue("fire").steps.map { it.id }

    /** The hero before [step] of the last two stories, with the gear that belongs there. */
    private fun sixth(step: String, place: String): Hero = fifth("none", place, "garden", "hearth", "shelf", "yard").let { h ->
        h.copy(
            done = (h.done + whole("empty") + Done("start.lantern", sent = true) + coastal.takeWhile { it != step }.map { Done(it, sent = true) } +
                if (step in coastal) emptyList() else (listOf("start.fire") + ashen.takeWhile { it != step } + listOf("start.sea", "sea.kai", "start.names")).map { Done(it, sent = true) }).distinctBy { it.step },
            learned = h.learned + teacher.lessons.chapters.map { "chapter.${it.id}" } + listOf("chapter.doing", "chapter.conditions", "chapter.wishes", "chapter.giving"), xp = 13_500, coins = 903, depth = 3, deepest = mapOf("halls" to 1),
            bag = h.bag + mapOf("kelp" to 6, "clam" to 5, "glass.sea" to 9, "bronze.old" to 11, "obsidian" to 4, "sulphur" to 3, "lily.fire" to 4, "ginseng" to 3, "lotus" to 4, "iron.star" to 5, "horn.oni" to 1, "feather.tengu" to 2, "draught.stone" to 2, "draught.fire_fine" to 1, "crown.regent" to 1, "ember" to 1, "sword.raimei_master" to 1, "rod.sea" to 1, "resin" to 6, "salt" to 8, "sage" to 6, "coal" to 9),
            worn = mapOf(Slot.WEAPON to "sword.star_fine", Slot.BODY to "mail.bronze_fine", Slot.HEAD to "helm.bronze_fine", Slot.HANDS to "gloves.oni", Slot.FEET to "geta.tengu", Slot.TRINKET to "amulet.moon"),
            skills = h.skills + mapOf(Skill.BREWING to 120, Skill.CRAFTING to 900), catches = h.catches + mapOf("fish.tai" to Catch(3, 71), "fish.fugu" to Catch(1, 33)), foes = h.foes + mapOf("octopus" to 1, "lion" to 3, "tengu" to 1, "eel" to 2),
        )
    }
    private fun far(place: String, screen: Screen = Screen.WORLD, step: String = "fire.end", now: Moment = noon) = game(sixth(step, place), screen, now).with(all)

    @Test fun harbourLights() = show("coast-harbour", far("harbour", step = "lantern.chiyo", now = evening))
    @Test fun lanternWorkshop() = show("coast-lanterns", far("lanterns"))
    @Test fun saltBeach() = show("coast-beach", far("beach"))
    @Test fun outerRocks() = show("coast-rocks", far("rocks"))
    @Test fun lighthouse() = show("coast-lighthouse", far("lighthouse", now = Moment(noon.millis + Moment.DAY / 2)))
    @Test fun causeway() = show("coast-causeway", far("causeway", step = "lantern.octopus"))
    @Test fun forum() = show("coast-forum", far("forum", step = "lantern.stones"))
    @Test fun forumLater() = show("coast-forum-later", far("forum"), dark = true)
    @Test fun thousandSteps() = show("ash-steps", far("steps", step = "fire.tengu"))
    @Test fun cloudTemple() = show("ash-temple", far("temple", step = "fire.bell"))
    @Test fun kettleHouse() = show("ash-kettle", far("kettle", step = "fire.sui"))
    @Test fun ashGate() = show("ash-gate", far("ashgate"))
    @Test fun ashField() = show("ash-field", far("ashfield", step = "fire.oni"))
    @Test fun warmSpring() = show("ash-spring", far("spring", now = evening))
    @Test fun crater() = show("ash-crater", far("crater", step = "fire.dragon"))
    @Test fun mapCoast() = show("coast-map", far("beach", Screen.MAP))
    @Test fun mapSummit() = show("ash-map", far("temple", Screen.MAP))
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallMapSummit() = show("small-ash-map", far("temple", Screen.MAP))
    @Test fun talkChiyo() = show("coast-chiyo", talk(far("harbour", step = "lantern.chiyo", now = evening), "chiyo"))
    @Test fun talkTsubaki() = show("coast-tsubaki", talk(far("forum", step = "lantern.tsubaki"), "tsubaki"))
    @Test fun talkSui() = show("ash-sui", talk(far("kettle", step = "fire.sui"), "sui"))
    @Test fun talkHomura() = show("ash-homura", talk(far("ashgate", step = "fire.homura"), "homura"))
    @Test fun talkEnku() = show("ash-enku", talk(far("temple", step = "fire.enku"), "enku"))
    @Test fun talkDragon() = show("ash-dragon", talk(far("crater", step = "fire.choice"), "dragon"), dark = true)
    @Test fun decideLantern() = show("coast-decide", far("harbour", step = "lantern.choice", now = evening))
    @Test fun decideFire() = show("ash-decide", far("crater", step = "fire.choice"))

    private fun brewing(turns: Int, wrong: Int = -1, told: Boolean = false, seed: Long = 5): GameState {
        val at = Cauldron("brew.draught.fire".takeIf { it in world.content.recipes } ?: world.content.recipes.values.first { it.makes == "draught.fire" }.id, seed, 5, told)
        val full = world.brew(at)
        val acts = List(turns) { i -> full.right(full.sights[i]).let { r -> if (i == wrong) io.github.abecedapo.tabiji.rules.Ladle.entries.first { it != r } else r } }
        return far("kettle", Screen.KETTLE).let { g -> g.copy(hero = g.hero!!.copy(brew = at.copy(acts = acts)), kettle = KettleRun(world.brew(at.copy(acts = acts)))) }
    }
    @Test fun brewList() = show("brew-list", far("kettle", Screen.KETTLE))
    @Test fun brewHerbs() = show("brew-herbs", far("kettle", Screen.KETTLE)) { rule.onNodeWithText("Fire in the belly").performScrollTo().performClick() }
    @Test fun brewFirst() = show("brew-first", brewing(0))
    @Test fun brewWrong() = show("brew-wrong", brewing(3, wrong = 2), dark = true)
    @Test fun brewTold() = show("brew-told", brewing(2, told = true, seed = 9))
    @Test fun brewDone() = show("brew-done", brewing(6).let { it.copy(kettle = it.kettle.copy(made = "draught.fire_master", count = 2, news = listOf(News.Better(Skill.BREWING, 6), News.Experience(24))), hero = it.hero!!.copy(brew = null, bag = it.hero!!.bag + ("draught.fire_master" to 2))) })
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallBrew() = show("small-brew", brewing(3, wrong = 2))
    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeBrew() = show("large-brew", brewing(1))
    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingBrew() = show("lying-brew", brewing(1))

    @Test fun anvilList() = show("anvil-list", far("ashgate", Screen.WORKSHOP))
    @Test fun anvilNameless() = show("anvil-nameless", far("ashgate", Screen.WORKSHOP)) { rule.onNodeWithText("Raimei").performScrollTo().performClick() }
    @Test fun bagLegend() = show("bag-legend", far("temple", Screen.BAG)) { rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction()).performScrollToNode(androidx.compose.ui.test.hasText("aimei", substring = true)); rule.onNodeWithText("aimei", substring = true).performClick() }
    @Test fun bagDraught() = show("bag-draught", far("temple", Screen.BAG)) { rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction()).performScrollToNode(androidx.compose.ui.test.hasText("ire in the belly", substring = true)); rule.onNodeWithText("ire in the belly", substring = true).performClick() }
    @Test
    @Config(qualifiers = "w411dp-h2900dp-xhdpi")
    fun heroFar() = show("long-hero-far", far("temple", Screen.HERO).let { it.copy(hero = it.hero!!.copy(draught = "draught.fire_fine", draughtUntil = noon.millis + 100_000)) })
    @Test
    @Config(qualifiers = "w411dp-h2600dp-xhdpi")
    fun journalFar() = show("long-journal-far", far("temple", Screen.JOURNAL, step = "fire.wishes"))
    @Test
    @Config(qualifiers = "w411dp-h3600dp-xhdpi")
    fun learnFar() = show("long-learn-far", game(sixth("fire.wishes", "temple"), Screen.LEARN).with(all))
    @Test
    @Config(qualifiers = "w411dp-h5200dp-mdpi")
    fun bookFar() = show("long-book-far", far("temple", Screen.BOOK)) { rule.onNodeWithText("Enemies").performClick() }

    /** A puzzle where whole sentences stand on the stones. */
    private fun stones(id: String, stop: Int, wrong: Boolean = false, seat: Int? = null): GameState {
        val (place, puzzle) = world.content.puzzles.getValue(id)
        val cards = listOf(world.card(sixth("fire.end", place.id)).copy(lessons = teacher.lessons.lessons.map { it.id }), world.card(zan).copy(lessons = teacher.lessons.lessons.map { it.id }))
        val rounds = CrossingRounds(teacher.lessons, puzzle.script)
        var s = rounds.start(4, if (seat == null) cards.take(1) else cards)
        val turns = mutableListOf<io.github.abecedapo.tabiji.learn.CrossingTurn>()
        repeat(stop) { i -> turns += rounds.resolve(s, mapOf(s.reader to s.junction.let { j -> j.signs.indexOf(j.target).let { r -> if (wrong && i == stop - 1) (r + 1) % 3 else r } }.toString())).also { s = it.state } }
        val table = seat?.let { CoopView(SessionInfo("s", "K7RWQ2", 4, 2, it, id), true, listOf(Member(0, "Marcel", 0, cards[0]), Member(1, "Žan", 0, cards[1])), s, s.round, s.over, s.checksum(), turns, null, listOf(s.reader), Trouble.NONE) }
        return (if (seat == null) far(place.id, Screen.PUZZLE) else together(sixth("fire.end", place.id), place.id, Screen.PUZZLE).with(all)).copy(puzzle = PuzzleRun(puzzle, s, turns, seat ?: 0, table))
    }
    @Test fun stonesFirst() = show("stones-first", stones("stones", 0))
    @Test fun stonesWrong() = show("stones-wrong", stones("stones", 2, wrong = true))
    @Test fun bell() = show("bell-first", stones("bell", 0), dark = true)
    @Test fun beacon() = show("beacon-second", stones("beacon", 1))
    @Test fun stonesGuide() = show("stones-guide", (0..3).map { stones("stones", it, seat = 0) }.first { !it.puzzle!!.reads })
    @Test fun stonesReader() = show("stones-reader", (0..3).map { stones("stones", it, seat = 0) }.first { it.puzzle!!.reads })
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallStones() = show("small-stones", stones("bell", 2, wrong = true))

    private fun halls(id: String = "throne", seat: Int? = null, stop: (DelveState) -> Boolean) = mine(id, seat, stop = stop)
    @Test fun hallsDoors() = show("halls-doors", halls { it.doors.size == 2 })
    @Test fun hallsLock() = show("halls-lock", halls { it.lock != null && it.at > 0 })
    @Test fun hallsTrap() = show("halls-trap", halls { it.here?.chamber == Chamber.TRAP && it.at > 0 }, dark = true)
    @Test fun hallsVein() = show("halls-vein", halls { it.here?.chamber == Chamber.VEIN && it.digs == 2 })
    @Test fun hallsHoard() = show("halls-hoard", halls { it.here?.chamber == Chamber.HOARD })
    @Test fun hallsCamp() = show("halls-camp", halls(seat = 0) { it.here?.chamber == Chamber.CAMP })
    @Test fun hallsRegent() = show("halls-regent", halls { it.fight?.breed?.id == "regent" && it.fight!!.round > 2 })
    @Test fun hallsRegentDark() = show("halls-regent-dark", halls { it.fight?.breed?.phase == 2 && it.fight!!.faded }, dark = true)
    @Test fun hallsGuard() = show("halls-guard", halls { it.fight?.breed?.id == "soldier" && it.fight!!.intent == Intent.Harden })
    @Test fun hallsEel() = show("halls-eel", halls { it.fight?.breed?.id == "eel" && it.fight!!.intent == Intent.Harden })
    @Test fun hallsMask() = show("halls-mask", halls { it.fight?.breed?.id == "mask" && it.fight!!.faded })
    @Test fun hallsEnd() = show("halls-end", halls { it.over })

    private fun distant(id: String, stop: (FightState) -> Boolean): GameState {
        val place = world.content.foes.getValue(id).first.id
        val h = sixth(if (id == "octopus") "lantern.octopus" else "fire.$id".takeIf { it in ashen } ?: "fire.end", place)
        for (seed in 1L..80L) {
            val rs = mutableListOf<RoundResult>()
            var f = Fight.start(seed, listOf(world.loadout(h)), Breed.of(id))
            while (!f.over && !stop(f)) Fight.resolve(f, mapOf(0 to wise(f, 0))).let { rs += it; f = it.state }
            if (stop(f)) return game(h, Screen.FIGHT).copy(foe = id, counts = true, study = scholar, practice = PracticeFight(f, rs))
        }
        error("No round like this")
    }
    @Test fun fightOctopus() = show("fight-octopus", distant("octopus") { it.round == 3 })
    @Test fun fightLion() = show("fight-lion", distant("lion") { it.intent == Intent.Harden })
    @Test fun fightTengu() = show("fight-tengu", distant("tengu") { it.intent is Intent.Heavy })
    @Test fun fightOni() = show("fight-oni", distant("oni") { it.raging })
    @Test fun fightDragon() = show("fight-dragon", distant("dragon") { it.intent is Intent.Heavy })
    @Test fun fightDragonGlow() = show("fight-dragon-glow", distant("dragon") { it.breed.phase == 2 && it.intent == Intent.Harden }, dark = true)
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallDragon() = show("small-dragon", distant("dragon") { it.breed.phase == 3 })
    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun lyingTengu() = show("lying-tengu", distant("tengu") { it.intent is Intent.Heavy })

    @Test fun seaFishing() = show("sea-fishing", far("rocks", Screen.FISHING).let { g ->
        val cast = world.content.fish.getValue("fish.katsuo").let { f -> Cast("drift", f, 60, 5, Angling.signals(5, f.temper), Tackle(4, 5)) }
        g.copy(calm = true, fishing = FishingRun("drift", "bait.shrimp", cast, line = cast.hooked(), signal = 0))
    })
    @Test fun seaTame() = show("sea-tame", far("beach", Screen.TAMING, now = Moment(noon.millis - Moment.DAY / 4)).copy(taming = TameRun("turtle")))
    @Test fun houseFar() = show("house-kettle", far("home", Screen.HOUSE).let { it.copy(hero = it.hero!!.copy(marks = it.hero!!.marks + Done("room.kettle", null, true))) })
    @Test fun museumFar() = show("museum-far", far("museum", Screen.MUSEUM))
    @Test fun full() = show("full", game(later(2, "market"), Screen.WORLD).copy(unsaved = true))
    @Test @Config(fontScale = 1.8f) fun largeFull() = show("large-full", game(later(2, "market"), Screen.WORLD).copy(unsaved = true), dark = true)
    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun longMore() = show("long-more", game(later(2, "market"), Screen.MORE)) { rule.onNodeWithText("What the game is made with").performScrollTo().performClick() }
    @Test fun squareTasks() = show("world-tasks", game(later(2, "market")).copy(sheet = Sheet.TASKS))
    @Test fun squareAbout() = show("world-about", game(later(2, "riverbank")).copy(sheet = Sheet.PLACE))
    @Test fun lessons() = show("lessons", game(fresh, Screen.LESSONS).with(learner))
    @Test fun practice() = show("practice", learning(reader, Screen.PRACTICE))
    @Test fun shopKai() = show("shop-kai", far("harbour", Screen.SHOP).copy(shop = "kai"))
    @Test fun lessonIf() = show("lesson-if", lesson(page(teacher.startLesson(all, "e23", true, Random(2))) { it is Page.Asked }))
    @Test fun lessonIfRule() = show("lesson-if-rule", lesson(page(teacher.startLesson(all.copy(lessons = all.lessons - "e23"), "e23", false, Random(2))) { it !is Page.Asked }))

    @Test
    fun `a new player can start with taps alone`() {
        val controller = controller()
        rule.setContent {
            val state by controller.state.collectAsState()
            TabijiTheme(GameFont) { TabijiScreens(state, controller, art(), phone) }
        }
        fun tap(text: String) = rule.onNodeWithText(text).performScrollTo().performClick()
        tap("Begin the journey")
        tap("Bow")
        tap("Begin")
        rule.onNodeWithText("Village square").assertIsDisplayed()
        tap("Haru")
        tap("Nice to meet you, Haru.")
        tap("What do you need?")
        tap("I will have a look.")
        tap("I will remember.")
        rule.onNodeWithText("Get ready at Tetsu's forge").assertIsDisplayed()
        tap("Forge")
        rule.onNodeWithText("Bag").performClick()
        tap("Red remedy")
        rule.onNodeWithText("Drink it in a fight to recover health.").assertExists()
        rule.onNodeWithText("Hero").performClick()
        rule.onNodeWithText("Level 1").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/screens/tapped.png")
    }

    // ---- Friends, contests and duels

    private val bor = world.create("Bor", Look("umber", "tied", "amber", "madder", "pine"), Style.STAFF, Difficulty.NORMAL, Reading.KANA).hero.copy(xp = 2600, place = "harbour", worn = mapOf(Slot.WEAPON to "staff.walking", Slot.BODY to "mail.iron", Slot.HEAD to "helm.copper"))
    private val dana = world.create("Dana", Look("fair", "long", "chestnut", "plum", "wheat"), Style.BLADE, Difficulty.NORMAL, Reading.KANA).hero.copy(xp = 900, place = "inn")

    /** Four friends: one is here, one has written, one is private, and one is the companion. */
    private fun circle(companion: Boolean = false, calls: List<Call> = emptyList(), asks: List<Person> = emptyList(), trades: List<Trade> = emptyList(), scores: List<Score> = emptyList()): CircleView {
        fun person(id: String, h: Hero, idle: Int?, unread: Int = 0, about: String = "") = Person(id, h.name, h.name.lowercase().replace('ž', 'z') + "_k", "K7RWQ2XB", about, world.card(h), world.sheet(h, true), idle, unread = unread, companion = companion && id == "z")
        val friends = listOf(person("z", sixth("fire.end", "clearing").copy(name = "Žan", look = zan.look), 12, about = "I fish more than I should."), person("b", bor, 7300, unread = 2), person("d", dana, 200_000), Person("c", "Cene"))
        return CircleView(Circle(Me("me", "M4RC3L7Q", "marcel_r", "On the way to N3."), friends, asks, emptyList(), calls, scores, trades), connected = true)
    }

    private fun social(screen: Screen, view: CircleView = circle(), place: String = "minehead", step: String = "fire.end") = game(sixth(step, place).copy(coins = 340), screen).with(all).copy(circle = view)
    private fun CircleView.on(id: String) = copy(person = friend(id))
    private val busy get() = circle(
        calls = listOf(Call("s1", "z", "Žan", "deep", 4, 2, 4), Call("s2", "b", "Bor", "duel", 2, 1, 1)),
        asks = listOf(Person("e", "Eva", "eva", card = null, relation = Relation.ASKS, note = "From the school in Kranj"), Person("f", "Filip", relation = Relation.ASKED)),
        trades = listOf(Trade("t", "b", "Bor", false, "scale.dragon".takeIf { world.content.find(it) != null } ?: "branch.oak", 1, "coins", 120, TradeState.OPEN)),
    )

    @Test fun friends() = show("friends", social(Screen.FRIENDS, circle(companion = true)))
    @Test fun friendsNone() = show("friends-none", social(Screen.FRIENDS, CircleView(Circle(Me("me", "M4RC3L7Q")), connected = true)))
    @Test
    @Config(qualifiers = "w411dp-h1500dp-xhdpi")
    fun friendsBusy() = show("long-friends-busy", social(Screen.FRIENDS, busy))
    @Test fun people() = show("people", social(Screen.PEOPLE, circle().copy(found = listOf(Person("e", "Eva", "eva"), Person("g", "Eva", "eva_22", relation = Relation.ASKED)))))
    @Test
    @Config(qualifiers = "w411dp-h1700dp-xhdpi")
    fun person() = show("long-person", social(Screen.PERSON, circle().on("z")))
    @Test fun personPrivate() = show("person-private", social(Screen.PERSON, circle().on("c")), dark = true)
    @Test fun personNew() = show("person-new", social(Screen.PERSON, circle().copy(person = Person("e", "Eva", "eva", relation = Relation.NONE))))
    @Test fun visit() = show("visit", social(Screen.VISIT, circle().on("z")))
    private fun chatting(view: CircleView = circle()) = view.copy(
        person = view.friend("b"), saying = listOf(Saying("x", "b", "あした いく？")),
        chats = mapOf("b" to listOf(Message(1, "a", false, "Are you at the harbour already?", 90_000), Message(2, "b", true, "Not yet. I still have to learn the lesson about けど.", 89_900), Message(3, "c", false, "たいへん だけど、 おもしろい！", 240), Message(4, "d", false, "Then come down to the mine. There are two of us.", 200))),
    )
    @Test fun chat() = show("chat", social(Screen.CHAT, chatting()))
    @Test fun trade() = show("trade", social(Screen.TRADE, circle().on("b"))) { rule.onAllNodesWithContentDescription("Oak wood", substring = true)[0].performScrollTo().performClick(); rule.onNodeWithText("Coins").performScrollTo().performClick() }
    @Test
    @Config(qualifiers = "w411dp-h1500dp-xhdpi")
    fun me() = show("long-me", social(Screen.ME, circle().copy(recovery = "K7RWQ2XB4MNPT9CDEFGH")))
    @Test fun partyCall() = show("party-call", social(Screen.PARTY, circle().copy(calling = "deep")))
    private fun lobby(seat: Int) = circle().copy(party = PartyRun(SessionInfo("s", "K7RWQ2", 3, 4, seat, "deep", true), "deep", listOf(Member(0, if (seat == 0) "Marcel" else "Žan", 0, world.card(if (seat == 0) later(4, "square") else zan)), Member(1, "Bor", 0, world.card(bor)), Member(2, if (seat == 2) "Marcel" else "Dana", 14, world.card(dana))), seat, listOf("Žan", "Bor", "Dana")))
    @Test fun partyHost() = show("party-host", social(Screen.PARTY, lobby(0)))
    @Test fun partyGuest() = show("party-guest", social(Screen.PARTY, lobby(2), place = "square"), dark = true)

    /** Everybody hits, and whoever would fall drinks. */
    private fun four(people: Int = 4, stop: (FightState) -> Boolean): GameState {
        val heroes = listOf(later(4, "clearing"), zan, bor, dana).take(people)
        val party = heroes.map(world::card)
        var fight = Fight.start(5, party.map { it.loadout }, Breed.of("bear".takeIf { b -> world.content.foes.containsKey(b) } ?: "boar"))
        val results = mutableListOf<RoundResult>()
        while (!fight.over && !stop(fight)) {
            val r = Fight.resolve(fight, fight.activeSeats.associateWith { s -> fight.intent.let { i -> if (i is Intent.Heavy) Choice.entries.first { it.braces == i.direction } else if (fight.fighters[s].hp < 25) Choice.GUARD else Choice.ATTACK } })
            results += r
            fight = r.state
        }
        return social(Screen.FIGHT).copy(foe = "boar", counts = true, coop = CoopView(SessionInfo("s", "K7RWQ2", 5, people, 0), true, heroes.mapIndexed { i, h -> Member(i, h.name, if (i == 3) 9 else 0, party[i]) }, fight, fight.round, fight.over, fight.checksum(), results, null, listOf(0, 2), Trouble.NONE, 21))
    }
    @Test fun fightFour() = show("four-fight", four { it.round == 4 })
    @Test fun fightFourWord() = show("four-word", four { it.intent is Intent.Heavy && (it.intent as Intent.Heavy).wordSeat != 0 })
    @Test fun fightThree() = show("three-fight", four(3) { it.round == 3 }, dark = true)
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun fightFourSmall() = show("small-four", four { it.round == 4 })
    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun fightFourLying() = show("lying-four", four { it.round == 4 })

    private val contestDay get() = noon.contestDay
    private fun contest(d: Discipline, change: (ContestRun) -> ContestRun = { it }) = social(Screen.CONTEST).copy(contest = change(ContestRun(world.meeting(contestDay, d))))
    private fun entered(rank: Int = 2) = social(Screen.CONTESTS, circle(scores = listOf(Score("z", contestDay, "fishing", 210), Score("c", contestDay, "fishing", 96)))).let { it.copy(hero = it.hero!!.copy(contests = mapOf("fishing" to io.github.abecedapo.tabiji.world.Entry(contestDay, 168, rank)), ribbons = mapOf("fishing.1" to 2, "words.2" to 1, "tracking.3" to 4))) }
    @Test
    @Config(qualifiers = "w411dp-h1300dp-xhdpi")
    fun contests() = show("long-contests", entered())
    @Test fun contestFish() = show("contest-fish", contest(Discipline.FISHING))
    @Test fun contestLine() = show("contest-line", contest(Discipline.FISHING) { r -> r.copy(points = listOf(64), line = Angling.answer(Angling.hooked(5, r.meeting.fish[1].temper, Contest.TACKLE), Hand.HOLD), pulled = Pulled(Act.RUN, Hand.HOLD)) })
    @Test fun contestTried() = show("contest-tried", contest(Discipline.FISHING) { r -> r.copy(points = listOf(64, 0), line = generateSequence(Angling.hooked(5, r.meeting.fish[1].temper, Contest.TACKLE)) { Angling.answer(it, Hand.PULL) }.first { it.over }) })
    @Test fun contestTrail() = show("contest-trail", contest(Discipline.TRACKING) { r -> r.copy(stalk = generateSequence(Tracking.start(r.trail.seed, r.trail.quarry.beast, Contest.SKILL, Contest.AIM, false)) { Tracking.move(it, Tracking.best(it)) }.drop(3).first(), moved = Move.STEP) }, dark = true)
    @Test
    @Config(qualifiers = "w411dp-h1200dp-xhdpi")
    fun contestEnd() = show("long-contest-end", entered(1).copy(screen = Screen.CONTEST, contest = ContestRun(world.meeting(contestDay, Discipline.FISHING), listOf(64, 0, 104), news = listOf(News.Coins(45), News.Experience(40)))))
    @Test
    @Config(qualifiers = "w411dp-h1200dp-xhdpi")
    fun contestWords() = show("long-contest-words", social(Screen.CONTEST).let { g -> g.copy(hero = g.hero!!.copy(contests = mapOf("words" to io.github.abecedapo.tabiji.world.Entry(contestDay, 145, 3))), contest = ContestRun(world.meeting(contestDay, Discipline.WORDS), listOf(145), news = listOf(News.Coins(18), News.Experience(22)),
        ended = Ended(QuizKind.CONTEST, "contest.1", "Twelve words", 0, 10, 2, mistakes = listOf(Verdict(false, "nu", "ne", "ね is ne. You said nu, that is ぬ."), Verdict(false, "x", "いかない", "いく becomes いかない, because く turns into か.")), marks = List(12) { it !in 3..4 }))) })

    private fun duel(rival: String, rounds: Int, study: Study = all): GameState {
        val r = world.content.rivals.first { it.being == rival }
        var run = DuelRun(Duel.start(11), r, world.content.beings.getValue(rival).name, "duel")
        repeat(rounds) { if (!run.state.over) { val d = Duel.resolve(run.state, mapOf(0 to run.state.duelists[0].lean, 1 to r.sparring.move(run.state, 1, SeededRandom(it + 3L)))); run = run.copy(state = d.state, rounds = run.rounds + d) } }
        return social(Screen.DUEL).with(study).copy(duel = if (run.state.over) run.copy(news = listOf(News.Coins(20), News.Experience(40))) else run)
    }
    @Test fun claim() = show("claim", GameState(screen = Screen.CLAIM, online = true))
    @Test fun duels() = show("duels", social(Screen.DUELS).let { it.copy(hero = it.hero!!.copy(duels = mapOf("gen" to 3, "sota" to 1, "friends" to 2))) })
    @Test fun duelStart() = show("duel-start", duel("gen", 0, Study(lessons = setOf("h1"))))
    @Test fun duelLater() = show("duel-later", duel("tsubaki", 4))
    @Test fun duelEnd() = show("duel-end", duel("sota", 20), dark = true)
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun duelSmall() { show("small-duel", duel("tsubaki", 4)); rule.onNodeWithText("Guard").assertIsDisplayed(); rule.onNodeWithText("Tsubaki says").assertIsDisplayed() }
    @Test
    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    fun duelLying() = show("lying-duel", duel("tsubaki", 4))
    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun duelLarge() = show("large-duel", duel("ren", 2))
    private fun friendly(playing: Boolean) = duel("gen", if (playing) 3 else 0).let { g -> val d = g.duel!!; g.copy(duel = d.copy(rival = null, name = "Žan", table = CoopView(SessionInfo("s", "K7RWQ2", 11, 2, 0, "duel"), playing, listOf(Member(0, "Marcel", 0, world.card(fresh))) + if (playing) listOf(Member(1, "Žan", 0, world.card(zan))) else emptyList(), d.state, d.state.round, false, "", d.rounds, if (playing) "GUARD" else null, listOf(1), Trouble.NONE, if (playing) 19 else null))) }
    @Test fun duelFriend() = show("duel-friend", friendly(true))
    @Test fun duelWaiting() = show("duel-waiting", friendly(false))
    @Test
    @Config(qualifiers = "w411dp-h1500dp-xhdpi")
    fun feats() = show("long-feats", social(Screen.FEATS))
    @Test fun journalLast() = show("journal-last", social(Screen.JOURNAL))
    @Test fun worldFriends() = show("world-friends", social(Screen.WORLD, busy))
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallPerson() = show("small-person", social(Screen.PERSON, circle().on("z")))
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallChat() { show("small-chat", social(Screen.CHAT, chatting())); rule.onNodeWithText("Send").assertIsDisplayed() }
    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun largeFriends() = show("large-friends", social(Screen.FRIENDS, busy))
}
