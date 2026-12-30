package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.rules.Act
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Brew
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Haul
import io.github.abecedapo.tabiji.rules.HaulTurn
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Line
import io.github.abecedapo.tabiji.rules.LineEnd
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Pot
import io.github.abecedapo.tabiji.rules.Shaft
import io.github.abecedapo.tabiji.rules.Signal
import io.github.abecedapo.tabiji.rules.Stalk
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.session.HaulTable
import io.github.abecedapo.tabiji.world.CRUMBS
import io.github.abecedapo.tabiji.world.Cast
import io.github.abecedapo.tabiji.world.Landing
import io.github.abecedapo.tabiji.world.Main
import io.github.abecedapo.tabiji.world.Master
import io.github.abecedapo.tabiji.world.Material
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.Trail
import io.github.abecedapo.tabiji.world.Walk
import io.github.abecedapo.tabiji.world.Walked
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.approach
import io.github.abecedapo.tabiji.world.baits
import io.github.abecedapo.tabiji.world.brew
import io.github.abecedapo.tabiji.world.canFish
import io.github.abecedapo.tabiji.world.canGather
import io.github.abecedapo.tabiji.world.cast
import io.github.abecedapo.tabiji.world.clean
import io.github.abecedapo.tabiji.world.cook
import io.github.abecedapo.tabiji.world.deliver
import io.github.abecedapo.tabiji.world.dig
import io.github.abecedapo.tabiji.world.follow
import io.github.abecedapo.tabiji.world.home
import io.github.abecedapo.tabiji.world.hooked
import io.github.abecedapo.tabiji.world.ladle
import io.github.abecedapo.tabiji.world.landed
import io.github.abecedapo.tabiji.world.lay
import io.github.abecedapo.tabiji.world.missed
import io.github.abecedapo.tabiji.world.pick
import io.github.abecedapo.tabiji.world.pot
import io.github.abecedapo.tabiji.world.put
import io.github.abecedapo.tabiji.world.steep
import io.github.abecedapo.tabiji.world.stroke
import io.github.abecedapo.tabiji.world.surface
import io.github.abecedapo.tabiji.world.tell
import io.github.abecedapo.tabiji.world.walk
import io.github.abecedapo.tabiji.world.work
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What the hands did with the last movement of the fish. */
data class Pulled(val act: Act, val hand: Hand)

/** A morning at the water. It is not saved: whoever leaves loses the bait and nothing else. */
data class FishingRun(
    val spot: String, val bait: String = CRUMBS,
    /** The line is in the water. */
    val cast: Cast? = null,
    /** Which signal the float shows. */
    val signal: Int = 0,
    /** A fish is on the hook. */
    val line: Line? = null,
    val pulled: Pulled? = null,
    /** How the last cast ended, if there was no fish. */
    val told: String? = null,
    /** What the last fish brought. */
    val news: List<News> = emptyList(),
    val question: Question? = null,
    val verdict: Verdict? = null,
) {
    val shown: Signal? get() = cast?.signals?.getOrNull(signal)?.takeIf { line == null }
    val landed: Boolean get() = line?.end == LineEnd.LANDED && news.isEmpty()
    val choosing: Boolean get() = cast == null && question == null
}

/** A walk through the green. The bag is saved after every stop, the walk itself is not. */
data class GatherRun(val walk: Walk, val news: List<News> = emptyList())

/** What just happened at the workbench. */
data class BenchRun(val good: Boolean? = null, /** The finished thing. */ val made: String? = null, val count: Int = 0, val news: List<News> = emptyList())

/** The very strong fish, alone or with [table] together. */
data class HaulRun(val master: Master, val haul: Haul, /** Names the attempt, so that it is paid once. */ val key: String, val turns: List<HaulTurn> = emptyList(), val seat: Int = 0, val table: HaulTable? = null) {
    val holds: Boolean get() = haul.holder == seat

    /** Sees what the fish does. Alone, one is both. */
    val watches: Boolean get() = table == null || !holds
}

/** A shaft in the rock. What it gives is paid at its end. */
data class DigRun(val vein: String, val shaft: Shaft, val news: List<News> = emptyList())

/** A hunt: first the two signs, then the animal. */
data class HuntRun(val trail: Trail, val stalk: Stalk? = null, /** The first sign was the fresh one. */ val right: Boolean = true, val moved: Move? = null, val news: List<News> = emptyList())

/** What just came out of the pot. */
/** A brew in the kettle, and what came out of the last one. */
data class KettleRun(val brew: Brew? = null, val made: String? = null, val count: Int = 0, val news: List<News> = emptyList())

data class KitchenRun(val pot: Pot? = null, val made: String? = null, val count: Int = 0, val news: List<News> = emptyList())

/** Everything between the player and the river, the forest and the workbench. */
class FieldDesk internal constructor(
    private val memory: Memory,
    private val state: MutableStateFlow<GameState>,
    private val world: World,
    private val teacher: Teacher,
    private val random: Random,
    private val desk: StudyDesk,
    private val become: (Result, Boolean) -> Unit,
) {
    private val now: GameState get() = state.value

    /** Without a time limit the float waits for the player. */
    fun calm(on: Boolean) {
        memory.write(CALM, if (on) "1" else null)
        state.update { it.copy(calm = on) }
    }

    // ---- Fishing

    fun openFishing() {
        val hero = now.hero ?: return
        if (!world.canFish(hero)) return
        val spots = world.content.place(hero.place).spots.map { it.id }
        val last = now.fishing
        val bait = last?.bait?.takeIf { b -> world.baits(hero).any { it.id == b } } ?: CRUMBS
        state.update { it.copy(screen = Screen.FISHING, fishing = FishingRun(last?.spot?.takeIf { s -> s in spots } ?: spots.first(), bait)) }
    }

    private fun fishing(change: (FishingRun) -> FishingRun) = state.update { s -> s.copy(fishing = s.fishing?.let(change)) }

    fun spot(id: String) = fishing { if (it.choosing) it.copy(spot = id, told = null, news = emptyList()) else it }
    fun bait(id: String) = fishing { if (it.choosing) it.copy(bait = id, told = null, news = emptyList()) else it }

    /** At the hour that the player sees. */
    fun cast() {
        val run = now.fishing?.takeIf { it.choosing } ?: return
        val hero = now.hero ?: return
        val (result, cast) = world.cast(hero, run.spot, run.bait, now.now, random) ?: return
        become(result, false)
        fishing { FishingRun(run.spot, run.bait, cast) }
    }

    /** Goes on to the next signal, after its time or because the player waited. A bite that nobody answers is over. */
    fun wait(at: Int) {
        val run = now.fishing ?: return
        val shown = run.shown ?: return
        if (run.signal != at) return
        if (shown == Signal.BITE) lost("Too late. It took the bait and left.") else fishing { it.copy(signal = at + 1) }
    }

    fun hook() {
        val run = now.fishing ?: return
        val shown = run.shown ?: return
        if (shown == Signal.BITE) fishing { it.copy(line = run.cast!!.hooked()) }
        else lost(if (shown == Signal.NIBBLE) "Too early. It was only trying, and now it is gone." else "There was nothing yet. The bait fell off the hook.")
    }

    fun hand(hand: Hand) {
        val line = now.fishing?.line?.takeIf { !it.over } ?: return
        val after = Angling.answer(line, hand)
        fishing { it.copy(line = after, pulled = Pulled(line.act, hand)) }
        when (after.end) {
            LineEnd.SNAPPED -> lost("The line snapped. It was too tight.")
            LineEnd.SLIPPED -> lost("The hook slipped out. The line was too loose.")
            else -> Unit
        }
    }

    private fun lost(why: String) {
        now.hero?.let { become(world.missed(it), false) }
        fishing { again(it).copy(told = why) }
    }

    /** Ready for the next cast, with the same bait as long as there is some. */
    private fun again(run: FishingRun): FishingRun {
        val left = run.bait == CRUMBS || now.hero?.let { h -> h.count(run.bait) > 0 } == true
        return FishingRun(run.spot, if (left) run.bait else CRUMBS)
    }

    /** The fish is on land. A new one asks for its name, and now and then somebody at the water has a question. */
    fun land(keep: Boolean) {
        val run = now.fishing?.takeIf { it.landed } ?: return
        val cast = run.cast ?: return
        val hero = now.hero ?: return
        val first = cast.fish.id !in hero.catches
        val result = world.landed(hero, cast, if (keep) Landing.KEEP else Landing.RELEASE, now.now)
        if (result.hero == hero) return fishing { it.copy(told = (result.news.firstOrNull() as? News.Said)?.text) }
        become(result, false)
        val question = if (first) name(cast) else if (random.nextInt(ASKS) == 0) teacher.occasion(now.study, now.day, random) else null
        fishing { again(it).copy(news = result.news, question = question) }
    }

    /** Which line in the fish book is this one? */
    private fun name(cast: Cast): Question? {
        val word = world.content.words.getValue(cast.fish.word)
        if (!teacher.canRead(now.study, word.kana)) return null
        val others = world.content.fish.values.map { world.content.words.getValue(it.word).kana }.filter { it != word.kana && it.length == word.kana.length }.shuffled(random).take(2)
        val more = world.content.fish.values.map { world.content.words.getValue(it.word).kana }.filter { it != word.kana && it !in others }.shuffled(random).take(3 - others.size)
        return Question(NAME, Ask.SIGN, word.romaji, word.kana, word.kana, (others + more + word.kana).shuffled(random), word.meaning, tell = "${word.kana} is ${Kana.romaji(word.kana)}.")
    }

    fun answer(given: String) {
        val run = now.fishing ?: return
        val q = run.question?.takeIf { run.verdict == null } ?: return
        val verdict = if (q.card == NAME) {
            desk.read(q.kana, given == q.right)
            Verdict(given == q.right, given, q.right, if (given == q.right) null else "${q.tell} You chose $given, that is ${Kana.romaji(given)}.")
        } else teacher.answered(now.study, q, given, now.day).let { (study, v) -> desk.keep(study); if (v.good) desk.practise(q); v }
        val bonus = if (verdict.good) now.hero?.let(world::recalled) else null
        if (bonus != null) become(bonus, false)
        fishing { it.copy(verdict = verdict, news = it.news + bonus?.news.orEmpty()) }
    }

    /** Away from the question, back to the water. */
    fun goOn() = fishing { it.copy(question = null, verdict = null) }

    fun clean(fish: String) = now.hero?.let { become(world.clean(it, fish), true) } ?: Unit

    // ---- Gathering

    fun openGathering() {
        val hero = now.hero ?: return
        if (!world.canGather(hero)) return
        walked(world.walk(hero, now.now, random))
    }

    fun approach(patch: String) = now.gathering?.let { g -> state.update { it.copy(gathering = GatherRun(world.approach(g.walk, patch, random))) } } ?: Unit
    fun tell(first: Boolean) = walk { hero, walk -> world.tell(hero, walk, first, now.now, random) }
    fun pick(all: Boolean) = walk { hero, walk -> world.pick(hero, walk, all, now.now, random) }

    private fun walk(step: (io.github.abecedapo.tabiji.world.Hero, Walk) -> Walked) {
        val hero = now.hero ?: return
        val run = now.gathering ?: return
        walked(step(hero, run.walk))
    }

    private fun walked(w: Walked) {
        become(w.result, false)
        state.update { it.copy(screen = Screen.GATHERING, gathering = GatherRun(w.walk, w.result.news)) }
    }

    // ---- The workbench

    fun openBench() = state.update { it.copy(screen = Screen.WORKSHOP, bench = BenchRun()) }

    fun lay(recipe: String, material: Material?) {
        val hero = now.hero ?: return
        val result = world.lay(hero, recipe, material, random)
        if (result.hero == hero) return
        become(result, false)
        state.update { it.copy(bench = BenchRun()) }
    }

    fun work(bold: Boolean) {
        val hero = now.hero?.takeIf { it.work != null } ?: return
        val done = world.work(hero, bold, now.now)
        become(done.result, false)
        state.update { it.copy(bench = BenchRun(done.good, done.made, done.count, done.result.news)) }
    }

    // ---- Under the hill

    fun openVeins() = state.update { it.copy(screen = Screen.DIGGING, digging = null) }

    fun openDig(vein: String) {
        val hero = now.hero ?: return
        val (result, shaft) = world.dig(hero, vein, now.now, random) ?: return
        become(result, false)
        state.update { it.copy(screen = Screen.DIGGING, digging = DigRun(vein, shaft)) }
    }

    fun stroke(stroke: Stroke) {
        val hero = now.hero ?: return
        val run = now.digging?.takeIf { !it.shaft.over } ?: return
        val (result, shaft) = world.stroke(hero, run.shaft, stroke)
        become(result, false)
        dug(run.copy(shaft = shaft))
    }

    /** Out, with everything that was found. */
    fun climb() = now.digging?.takeIf { !it.shaft.over }?.let { dug(it.copy(shaft = Digging.leave(it.shaft))) } ?: Unit

    /** Back to the daylight without another look. */
    fun leaveShaft() {
        now.digging?.takeIf { !it.shaft.over }?.let { dug(it.copy(shaft = Digging.leave(it.shaft)), tell = true) }
        state.update { it.copy(screen = Screen.WORLD, digging = null) }
    }

    private fun dug(run: DigRun, tell: Boolean = false) {
        val result = if (run.shaft.over) now.hero?.let { world.surface(it, run.shaft, now.now) } else null
        if (result != null) become(result, tell)
        state.update { it.copy(digging = run.copy(news = result?.news.orEmpty())) }
    }

    // ---- Behind an animal

    fun openHunt() {
        val hero = now.hero ?: return
        val (result, trail) = world.follow(hero, now.now, random) ?: return
        become(result, false)
        state.update { it.copy(screen = Screen.TRACKING, hunt = HuntRun(trail)) }
    }

    /** Which of the two signs is followed. */
    fun sign(first: Boolean) {
        val hero = now.hero ?: return
        val run = now.hunt?.takeIf { it.stalk == null } ?: return
        state.update { it.copy(hunt = run.copy(stalk = world.approach(hero, run.trail, first), right = first == run.trail.freshFirst)) }
    }

    fun move(move: Move) {
        val hero = now.hero ?: return
        val run = now.hunt ?: return
        val stalk = run.stalk?.takeIf { !it.over } ?: return
        val after = Tracking.move(stalk, move)
        val result = if (after.over) world.home(hero, run.trail.quarry, after, now.now) else null
        if (result != null) become(result, false)
        state.update { it.copy(hunt = run.copy(stalk = after, moved = move, news = result?.news.orEmpty())) }
    }

    // ---- The kitchen

    fun openKitchen() = state.update { it.copy(screen = Screen.KITCHEN, kitchen = KitchenRun(it.hero?.pot?.let(world::pot))) }

    fun put(dish: String, main: Main) {
        val hero = now.hero ?: return
        val result = world.put(hero, dish, main, random)
        if (result.hero == hero) return
        become(result, false)
        openKitchen()
    }

    fun fire(fire: Fire) {
        val hero = now.hero?.takeIf { it.pot != null } ?: return
        val done = world.cook(hero, fire, now.now)
        become(done.result, false)
        state.update { it.copy(kitchen = KitchenRun(done.pot, done.made, done.count, done.result.news)) }
    }

    // ---- The kettle

    fun openKettle() = state.update { it.copy(screen = Screen.KETTLE, kettle = KettleRun(it.hero?.brew?.let(world::brew))) }

    fun steep(recipe: String) {
        val hero = now.hero ?: return
        val result = world.steep(hero, recipe, random)
        if (result.hero == hero) return
        become(result, false)
        openKettle()
    }

    /** Has the scroll read out by Sui. */
    fun readScroll() {
        val hero = now.hero?.takeIf { it.brew != null } ?: return
        become(Result(world.tell(hero)), false)
    }

    fun ladle(act: Ladle) {
        val hero = now.hero?.takeIf { it.brew != null } ?: return
        val done = world.ladle(hero, act, now.now)
        become(done.result, false)
        state.update { it.copy(kettle = KettleRun(done.brew, done.made, done.count, done.result.news)) }
    }

    fun deliver(order: String) = now.hero?.let { become(world.deliver(it, order, now.now), true) } ?: Unit

    companion object {
        const val CALM = "calm"

        /** One cast in so many brings a question. */
        const val ASKS = 6

        /** Marks the question for the name of a new fish. */
        const val NAME = "name"
    }
}
