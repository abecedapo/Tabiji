package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Fsrs
import io.github.abecedapo.tabiji.learn.Grade
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Trap
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Bond
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Done
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Saves
import io.github.abecedapo.tabiji.world.Slot
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.knows
import io.github.abecedapo.tabiji.world.pick
import java.util.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent

class FakeMemory(override var name: String) : Memory {
    val texts = mutableMapOf<String, String>()

    /** A device without any room left. */
    var full = false
    override var identity: Identity? = null
    override var session: SessionInfo? = null
    override var taught = false
    override fun read(key: String) = texts[key]
    override fun write(key: String, text: String?) { if (full && text != null) throw java.io.IOException("No space left on device"); if (text == null) texts.remove(key) else texts[key] = text }
}

/** Everything that tests need to play the game with taps, alone, in pairs or as a party. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class Players {
    protected val world = World(Content.load())

    protected fun TestScope.phone(memory: FakeMemory, server: GameServer?, seed: Long = 42L): Controller {
        var next = seed
        return Controller(memory, server, backgroundScope, StandardTestDispatcher(testScheduler), world, { START + currentTime }) { next++ }.also { memories[it] = memory }
    }

    protected fun TestScope.wait(ms: Long) { advanceTimeBy(ms); runCurrent() }

    /** The clock of the in-memory server follows the test clock. */
    protected fun TestScope.wait(ms: Long, server: InMemoryServer) { server.nowSeconds += ms / 1000; wait(ms) }

    protected fun Controller.begin(name: String, style: Style = Style.BLADE) = create(name, Look(), style, Difficulty.NORMAL, Reading.NEW)

    protected val Controller.now: GameState get() = state.value
    protected val Controller.hero get() = state.value.hero!!

    /** Reads what is new, answers, and is wrong now and then. Whoever is hurt drinks. */
    protected fun Controller.playTurn() {
        if (now.told?.waits == true) goOn()
        val asking = now.asking ?: return
        if (asking.teaches) understood()
        val me = now.fight!!.fighters[now.fightSeat]
        if (asking.strikes && me.canDrink && me.hp * 5 < me.maxHp * 2) return drink()
        answer(if ((asking.question.prompt.hashCode() + asking.turn) % 8 == 0) "x" else asking.question.right)
    }

    protected fun List<Controller>.fight(scope: TestScope) = repeat(60) { forEach { it.playTurn() }; scope.wait(1100) }

    protected suspend fun TestScope.pair(server: InMemoryServer, one: GameServer = server, two: GameServer = server): List<Controller> {
        val a = phone(FakeMemory("Ana"), one)
        val b = phone(FakeMemory("Bor"), two, seed = 7)
        a.begin("Ana"); b.begin("Bor", Style.BOW)
        a.inviteFriend(); wait(100)
        b.acceptFriend(a.now.friend.code!!.lowercase()); wait(10_000, server)
        return listOf(a, b)
    }

    /** The ways below. Whoever plays them knows most of their tricks. */
    protected fun Controller.below(random: Random) {
        val run = now.delve ?: return
        val s = run.state
        if (s.over) return leaveFight()
        if (!run.entered) return enterDelve()
        if (s.fight != null) return playTurn()
        if (run.moved != null || run.seat !in s.seats) return
        val sure = random.nextInt(5) > 0
        delve(
            when {
                s.lock != null -> if (sure) s.lock!!.right else random.nextInt(3)
                s.here?.chamber == Chamber.TRAP -> if (sure) Trap.valueOf(s.here!!.what).right else random.nextInt(3)
                s.here?.chamber == Chamber.HOARD -> random.nextInt(3)
                s.here?.chamber == Chamber.VEIN -> if (s.digs < 2) 0 else 1
                s.here?.chamber == Chamber.CAMP -> 0
                else -> random.nextInt(s.doors.size)
            }.toString(),
        )
    }

    /** A lesson, an exam or a practice from start to end. */
    protected fun Controller.run(knows: (Int) -> Boolean = { true }) {
        var n = 0
        repeat(400) {
            if (now.screen != Screen.LESSON) return
            val quiz = now.study.running ?: return
            val q = (quiz.page as? Page.Asked)?.question
            if (q == null || quiz.verdict != null) desk.next()
            else desk.answer(if (q.options.isEmpty() || knows(n++)) q.right else q.options.first { it != q.right })
        }
        error("a run never ends")
    }

    protected val memories = mutableMapOf<Controller, FakeMemory>()

    protected fun copy(from: Controller): FakeMemory = memories.getValue(from)

    /** Somebody who has everything opened, at [place]. */
    protected fun veteran(name: String, place: String): io.github.abecedapo.tabiji.world.Hero {
        val quests = world.content.quests
        val done = quests.values.filter { it.id !in setOf("below", "web", "oak") }.flatMap { q -> listOf(Done("start.${q.id}", sent = true)) + q.steps.map { Done(it.id, sent = true) } }
        return world.create(name, Look(), Style.BLADE, Difficulty.NORMAL, Reading.KANA).hero.copy(
            place = place, known = world.content.places.keys - "hollow", done = done, unlocked = world.content.unlocks.map { it.id }.toSet(), xp = 6000, coins = 100, depth = 0,
            learned = quests.values.flatMap { q -> q.steps.mapNotNull { it.learned } }.toSet() + setOf("chapter.adjectives", "chapter.places", "chapter.clauses"),
            bag = mapOf("remedy" to 5, "pick.iron" to 1, "branch.oak" to 4, "leek" to 2, "salt" to 2, "meat" to 4, "stew.meat" to 1),
            worn = mapOf(Slot.WEAPON to "sword.iron_fine", Slot.BODY to "mail.iron_fine", Slot.HEAD to "helm.copper", Slot.HANDS to "bracers.copper"),
        )
    }

    protected fun TestScope.veteran(name: String, place: String, server: GameServer?, seed: Long, from: FakeMemory = FakeMemory(name), friend: Bond? = null): Controller {
        from.write(Memory.HERO, Saves.write(veteran(name, place).copy(friend = friend)))
        val teacher = Teacher(Lessons.load())
        val ago = START / Moment.DAY - 3
        // Every sentence was learned some days ago, so the questions of a fight have something to ask.
        val cards = teacher.lessons.cards.values.filter { it.written || it.tasks.isNotEmpty() }.map { it.id }
        val known = Study(lessons = teacher.lessons.lessons.map { it.id }.toSet(), cards = cards.associateWith { Fsrs.review(null, Grade.GOOD, ago) })
        from.write(Memory.STUDY, Study.write(listOf("もり", "かわ", "みぎ", "ひだり", "いのしし").fold(known) { s, w -> teacher.meet(s, w, ago) }))
        return phone(from, server, seed)
    }

    protected fun TestScope.through(pair: List<Controller>, server: InMemoryServer? = null, random: Random = Random(4)) = repeat(400) {
        pair.forEach { p -> if (p.now.delve?.state?.over == false) p.below(random) }
        if (server == null) wait(1000) else wait(1100, server)
    }

    protected companion object {
        const val START = 1_798_500_000_000L - 1_798_500_000_000L % Moment.DAY
    }
}
