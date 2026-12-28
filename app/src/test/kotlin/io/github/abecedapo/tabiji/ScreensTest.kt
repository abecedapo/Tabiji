package io.github.abecedapo.tabiji

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.abecedapo.tabiji.anki.AnkiDroid
import io.github.abecedapo.tabiji.ui.Platform
import androidx.compose.runtime.Composable
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.CrossingRounds
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Member
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme
import io.github.abecedapo.tabiji.ui.japanese
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.abecedapo.tabiji.game.Conflict
import io.github.abecedapo.tabiji.game.FriendView
import io.github.abecedapo.tabiji.game.PuzzleRun
import io.github.abecedapo.tabiji.game.StudyTimer
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Trial
import io.github.abecedapo.tabiji.game.RestorePoint
import io.github.abecedapo.tabiji.world.*
import org.junit.Rule
import kotlin.random.Random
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

    private val phone = object : Platform {
        override val version = "test"
        override val anki by lazy { AnkiDroid(rule.activity) }
        override val shareLabel = "Send the code"
        override fun requestAnki(onAnswer: () -> Unit) = onAnswer()
        override fun share(code: String, fight: Boolean) = Unit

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
    @Test fun anki() = show("anki", GameState(screen = Screen.ANKI))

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
}
