package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Ended
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Quiz
import io.github.abecedapo.tabiji.learn.QuizKind
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Branch
import io.github.abecedapo.tabiji.learn.Errand
import io.github.abecedapo.tabiji.learn.DareKind
import io.github.abecedapo.tabiji.learn.DareLevel
import io.github.abecedapo.tabiji.learn.Dares
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.learn.TaskKind
import io.github.abecedapo.tabiji.learn.Tutor
import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Help
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.Attribute
import io.github.abecedapo.tabiji.world.dare
import io.github.abecedapo.tabiji.world.dared
import io.github.abecedapo.tabiji.world.errand
import io.github.abecedapo.tabiji.world.practised
import io.github.abecedapo.tabiji.world.trained
import io.github.abecedapo.tabiji.world.week
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/** Which attribute grows with what one learns. */
val Branch.helps: Attribute
    get() = when (this) {
        Branch.VOCABULARY -> Attribute.AGILITY
        Branch.KANJI -> Attribute.DEFENSE
        Branch.GRAMMAR -> Attribute.INTELLIGENCE
        Branch.READING -> Attribute.WISDOM
        Branch.LISTENING -> Attribute.PERCEPTION
    }

/** Lessons, reviews and exams. Works without a friend and without a connection. */
class StudyDesk internal constructor(
    private val memory: Memory,
    private val state: MutableStateFlow<GameState>,
    private val world: World,
    val teacher: Teacher,
    private val clock: () -> Long,
    private val random: Random,
    /** Stores a changed hero, and tells about it if the second value is true. */
    private val become: (Result, Boolean) -> Unit,
) {
    private var askedAt = 0L

    /** Picks what to do today, and small jobs for what is hard. */
    val tutor = Tutor(teacher)

    /** Attributes that grew during a run. They are told at its end. */
    private val grown = mutableListOf<News>()

    /** Told about the end of a contest, which has a page of its own. */
    internal var contested: (Ended) -> Unit = {}
    private val study: Study get() = state.value.study
    private val day: Long get() = calendarDay(clock())

    internal fun load(): Study = memory.read(Memory.STUDY)?.let { Study.read(it) ?: memory.older(Memory.STUDY)?.let(Study::read) } ?: Study()

    internal fun keep(new: Study) {
        if (new == study) return
        memory.write(Memory.STUDY, Study.write(new))
        state.update { it.copy(study = new) }
    }

    /** What was learned and what the hero knows are stored apart. This brings them together again. */
    internal fun align() {
        val hero = state.value.hero ?: return
        keep(hero.words.mapNotNull { world.content.words[it]?.kana }.fold(study) { s, kana -> teacher.meet(s, kana, day) })
        val known = world.studied(hero, teacher.reached(study), fresh = false)
        if (known.hero != hero) become(known, true)
    }

    // ---- Today

    /** Whether this device can speak. A task that needs a voice depends on it. */
    fun voice(now: VoiceState) {
        if (now == state.value.voice) return
        state.update { it.copy(voice = now) }
        if (now != VoiceState.LOOKING && state.value.hero != null) plan()
    }

    /** Makes sure that there is a plan for today. */
    fun plan() = keep(study.copy(plan = tutor.plan(study, day, state.value.voice == VoiceState.READY)))

    fun startTask(index: Int) {
        val task = study.plan?.takeIf { it.day == day }?.tasks?.getOrNull(index) ?: return
        when (task.kind) {
            TaskKind.REVIEW -> startReview()
            TaskKind.LESSON -> startLesson(task.id)
            TaskKind.STORY -> startStory(task.id)
            TaskKind.LISTEN -> startListening()
            else -> begin(teacher.startDrill(study, task.cards, random, tutor.run(index), if (task.kind == TaskKind.PAIR) "Two that look for a fight" else "Training"))
        }
    }

    fun startStory(id: String) = begin(teacher.startStory(study, id, random))
    fun startListening() { teacher.startListening(study, day, random)?.let(::begin) }

    /** Jobs for what is hard right now, apart from those that were done today. */
    fun errands(now: GameState = state.value): List<Errand> {
        val hero = now.hero ?: return emptyList()
        return tutor.errands(now.study, now.day).filter { hero.days["${Tutor.ERRAND}${it.person}"] != now.day && it.place in hero.known }
    }

    fun startErrand(errand: Errand) = begin(teacher.startDrill(study, errand.cards, random, Tutor.ERRAND + errand.person, errand.title))

    /** A right answer, wherever it was given, makes the hero a little stronger. */
    internal fun practise(q: Question): List<News> {
        val (after, branch) = teacher.counts(study, q, day)
        if (branch == null) return emptyList()
        keep(after)
        val result = world.practised(state.value.hero ?: return emptyList(), branch.helps, 1, day)
        become(result, false)
        return result.news
    }

    // ---- Lessons

    fun startLesson(id: String, skip: Boolean = false) = begin(teacher.startLesson(study, id, skip, random))
    fun startReview() = begin(teacher.startReview(study, day, random))
    fun startExam(chapter: String) = begin(teacher.startExam(study, chapter, random))
    fun train(cards: List<String>) = begin(teacher.startDrill(study, cards, random))
    fun goOn() = begin(study)

    internal fun startContest(id: String, title: String, count: Int): Boolean {
        val new = teacher.startContest(study, id, title, count, day, random) ?: return false
        begin(new)
        return true
    }

    private fun begin(new: Study) {
        val next = new.running ?: return
        // Something else begins in the middle of a contest. Then the answers so far are the result.
        study.running?.takeIf { it.kind == QuizKind.CONTEST && it.id != next.id }?.let { old -> contested(ended(old)) }
        keep(new)
        plan()
        grown.clear()
        askedAt = clock()
        state.update { it.copy(screen = Screen.LESSON, ended = null, earned = emptyList(), problem = null) }
    }

    fun answer(given: String) {
        val quiz = study.running ?: return
        val question = (quiz.page as? Page.Asked)?.question ?: return
        if (quiz.verdict != null || given.isBlank()) return
        keep(teacher.answer(study, given, ((clock() - askedAt) / 1000).toInt(), day, random))
        askedAt = clock()
        val good = study.running?.let { if (it.kind.silent) it.good > quiz.good else it.verdict?.good } == true
        if (good && !question.again) { worked(question.card); grown += practise(question) }
        finish()
    }

    /** The next page, after an explanation or an answer. */
    fun next() {
        keep(teacher.turn(study, random))
        askedAt = clock()
        finish()
    }

    /** Gives up on what is running. Answers of a review count already. */
    fun drop() {
        val old = study.running
        keep(teacher.stop(study))
        if (old?.kind == QuizKind.CONTEST) return contested(ended(old))
        state.update { it.copy(screen = Screen.LEARN) }
    }

    private fun finish() {
        val (after, ended) = teacher.finish(study, day) ?: return
        val before = study.plan?.done.orEmpty()
        keep(tutor.did(after, ended.kind, ended.id, day))
        if (ended.kind == QuizKind.CONTEST) return contested(ended)
        val hero = state.value.hero ?: return
        val done = study.plan?.done.orEmpty()
        val monday = teacher.monday(day)
        val steps = listOf<(Hero) -> Result>(
            { world.studied(it, ended.reached, fresh = true) },
            { if (ended.kind == QuizKind.REVIEW) world.reviewed(it, day) else Result(it) },
            { if (ended.id.startsWith(Tutor.ERRAND)) world.errand(it, ended.id.removePrefix(Tutor.ERRAND), day, perfect = ended.bad == 0) else Result(it) },
            { if (done.size > before.size) world.trained(it, day, done.size) else Result(it) },
            { if (tutor.week(study, day) >= Tutor.WEEK) world.week(it, monday) else Result(it) },
        )
        val all = steps.fold(Result(hero, grown.toList())) { sum, step -> step(sum.hero).let { Result(it.hero, sum.news + it.news) } }
        grown.clear()
        become(all, false)
        state.update { it.copy(screen = Screen.RESULT, ended = ended, earned = joined(all.news)) }
        // There may be room for another task now.
        plan()
    }

    // ---- The daily quests

    val dares = Dares(teacher)

    fun startDare(nth: Int, level: DareLevel) {
        val hero = state.value.hero ?: return
        if (world.dared(hero, nth, day) != null || !dares.open(study)) return
        val kind = dares.of(day)[nth]
        val calm = state.value.calm
        val questions = dares.questions(study, kind, level, day, random).map { if (calm && kind != DareKind.MEMORY) it.copy(seconds = null) else it }
        state.update { it.copy(screen = Screen.DARE, dare = DareRun(nth, kind, level, questions)) }
    }

    /** The row was shown for long enough. */
    fun hideRow() = state.update { it.copy(dare = it.dare?.copy(shown = false)) }

    /** [given] is null if the time ran out. */
    fun answerDare(given: String?) {
        val run = state.value.dare?.takeIf { !it.over && it.verdict == null } ?: return
        val q = run.now.question
        val (after, verdict) = if (run.kind == DareKind.MEMORY) study to Verdict(given == q.right, given.orEmpty(), q.right, null) else teacher.answered(study, q, given.orEmpty(), day)
        keep(after)
        if (verdict.good && run.kind != DareKind.MEMORY) practise(q)
        state.update { it.copy(dare = run.copy(slips = run.slips + if (verdict.good) 0 else 1, verdict = verdict.takeIf { v -> !v.good }, at = run.at + if (verdict.good) 1 else 0, shown = run.kind == DareKind.MEMORY)) }
        if (verdict.good) endDare()
    }

    fun nextDare() {
        val run = state.value.dare?.takeIf { it.verdict != null } ?: return
        state.update { it.copy(dare = run.copy(verdict = null, at = run.at + 1)) }
        endDare()
    }

    private fun endDare() {
        val run = state.value.dare?.takeIf { it.over } ?: return
        val result = world.dare(state.value.hero ?: return, run.nth, day, !run.lost, run.level.xp, run.level.coins)
        become(result, false)
        state.update { it.copy(dare = run.copy(news = joined(result.news))) }
    }

    /** Whoever walks away in the middle has lost this one. */
    fun leaveDare() {
        val run = state.value.dare ?: return
        if (!run.over && run.at + run.slips > 0) state.value.hero?.let { become(world.dare(it, run.nth, day, false, 0, 0), false) }
        state.update { it.copy(screen = Screen.DARES, dare = null) }
    }

    /** A fight has ended. What it repeated and taught counts for the tasks of the day. */
    internal fun fought() {
        val before = study.plan?.done.orEmpty()
        keep(tutor.fought(study, day))
        val done = study.plan?.done.orEmpty()
        val hero = state.value.hero?.takeIf { done.size > before.size } ?: return
        val first = world.trained(hero, day, done.size)
        val week = if (tutor.week(study, day) >= Tutor.WEEK) world.week(first.hero, teacher.monday(day)) else Result(first.hero)
        become(Result(week.hero, first.news + week.news), false)
        state.update { it.copy(gained = joined(it.gained + first.news + week.news)) }
        plan()
    }

    /** Several small sums become one. */
    private fun joined(news: List<News>): List<News> {
        val xp = news.filterIsInstance<News.Experience>().sumOf { it.amount }
        val coins = news.filterIsInstance<News.Coins>().sumOf { it.amount }
        return news.filter { it !is News.Experience && it !is News.Coins } + listOfNotNull(xp.takeIf { it > 0 }?.let(News::Experience), coins.takeIf { it > 0 }?.let(News::Coins))
    }

    private fun ended(quiz: Quiz) = Ended(quiz.kind, quiz.id, quiz.title, 0, quiz.good, quiz.bad, mistakes = quiz.mistakes, marks = quiz.marks)

    // ---- Notes and settings

    fun write(card: String, text: String) = keep(teacher.write(study, card, text, null, clock()))
    fun typing(on: Boolean) = keep(study.copy(typing = on, settled = clock()))
    fun shares(on: Boolean) = keep(study.copy(shares = on, settled = clock()))

    /** A word from a puzzle was read, right or wrong. */
    internal fun read(kana: String, good: Boolean) = keep(teacher.read(study, kana, good, day))

    // ---- The friend

    /** What others see. A shared puzzle has to know the [lessons], everything else is only shown if the player wants that. */
    internal fun card(hero: Hero, lessons: Boolean = false): Card {
        val open = study.shares
        val level = teacher.level(study)
        return world.card(hero).copy(
            lessons = if (open || lessons) level.lessons.sorted() else emptyList(),
            strong = if (open) level.strong.sorted() else emptyList(),
            week = if (open) teacher.week(study, day) else null,
        )
    }

    /** New explanations become notes, and explanations of ours that worked are worth something. */
    internal fun hear(helps: List<Help>, friend: String) {
        var now = study
        helps.filter { it.mine && it.text != null && it.id !in now.heard }.forEach { h ->
            now = teacher.write(now, h.card, h.text.orEmpty(), friend, clock()).let { it.copy(heard = it.heard + h.id) }
        }
        keep(now)
        helps.filter { !it.mine && it.solved }.forEach { h -> praise(h, "Your explanation of ${teacher.lessons.cards[h.card]?.face ?: h.card} helped $friend.") }
    }

    /** The first right answer after an explanation. */
    private fun worked(card: String) {
        val help = state.value.friend.letter?.helps?.firstOrNull { it.mine && it.text != null && !it.solved && it.card == card } ?: return
        praise(help, null)
    }

    private fun praise(help: Help, say: String?) {
        val hero = state.value.hero ?: return
        val result = world.helped(hero, help.id, day)
        if (result.hero != hero) become(result.copy(news = listOfNotNull(say?.let(News::Said)) + result.news), say != null)
    }

    // ---- The timer

    /** Only for this device. The friend's timer arrives with [join]. */
    fun startTimer(minutes: Int) = state.update { it.copy(timer = StudyTimer(minutes, clock() + minutes * 60_000L, false, answers())) }
    internal fun stopTimer() = state.update { it.copy(timer = null) }

    private fun answers() = study.days[day] ?: 0

    internal fun join(minutes: Int, endsAt: Long) {
        val now = state.value.timer
        // The clocks and the connection move the end a little each time.
        if (now != null && now.shared && kotlin.math.abs(now.endsAt - endsAt) < 5_000) return
        if (endsAt > clock()) state.update { it.copy(timer = StudyTimer(minutes, endsAt, true, now?.from ?: answers())) }
    }

    internal fun checkTimer() {
        val timer = state.value.timer ?: return
        if (clock() < timer.endsAt) return
        val done = answers() - timer.from
        stopTimer()
        val hero = state.value.hero ?: return
        val say = News.Said("${timer.minutes} minutes are over. " + if (done == 1) "You gave one answer." else "You gave $done answers.")
        val result = if (done >= ENOUGH) world.sat(hero, day) else Result(hero)
        become(result.copy(news = listOf(say) + result.news), true)
    }

    private companion object {
        /** Fewer answers than this were not a study session. */
        const val ENOUGH = 5
    }
}
