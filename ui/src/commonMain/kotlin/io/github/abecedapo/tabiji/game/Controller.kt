package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Chapter
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Deed
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.RULES_VERSION
import io.github.abecedapo.tabiji.rules.DUEL_VERSION
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.DuelRound
import io.github.abecedapo.tabiji.rules.DuelState
import io.github.abecedapo.tabiji.session.Call
import io.github.abecedapo.tabiji.session.CoopClient
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.CrossingRounds
import io.github.abecedapo.tabiji.session.DelveRounds
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Haul
import io.github.abecedapo.tabiji.session.HaulRounds
import io.github.abecedapo.tabiji.world.Master
import io.github.abecedapo.tabiji.world.afterDelve
import io.github.abecedapo.tabiji.world.afterMaster
import io.github.abecedapo.tabiji.world.returned
import io.github.abecedapo.tabiji.world.runs
import io.github.abecedapo.tabiji.world.master
import io.github.abecedapo.tabiji.session.FightRounds
import io.github.abecedapo.tabiji.session.DuelRounds
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Person
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.SessionException
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.world.Attribute
import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Foe
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Help
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Puzzle
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.Saves
import io.github.abecedapo.tabiji.world.Slot
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.World
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

/** Everything the screens can ask for. Knows nothing about Android, so tests can drive it. */
class Controller(
    memory: Memory,
    private val server: GameServer?,
    private val scope: CoroutineScope,
    private val network: CoroutineDispatcher,
    val world: World,
    private val clock: () -> Long = System::currentTimeMillis,
    teacher: Teacher = Teacher(Lessons.load()),
    private val newSeed: () -> Long,
) {
    private val memory = PatientMemory(memory)
    private val mutable = MutableStateFlow(
        load().let { hero ->
            GameState(
                screen = if (hero == null) Screen.TITLE else Screen.WORLD,
                name = memory.name, online = server != null, hero = hero, now = Moment(clock()),
                canContinue = server != null && memory.session != null, points = readPoints(),
            )
        },
    )
    val state: StateFlow<GameState> = mutable.asStateFlow()

    private val random = Random(newSeed())

    /** The questions of a fight. */
    private val battle = BattleDesk(teacher, random)

    /** Everything about lessons. */
    val desk = StudyDesk(memory, mutable, world, teacher, clock, random) { result, tell -> become(result, tell) }

    /** Fishing, gathering and building. */
    val field = FieldDesk(memory, mutable, world, teacher, random, desk) { result, tell -> become(result, tell) }

    /** Cards from the player's own decks. */
    val cards = CardDesk(mutable, world, desk, scope, network, clock) { result, tell -> become(result, tell) }

    /** The house, the museum and the animals. */
    val home = HomeDesk(mutable, world, random, { hurryWorld.trySend(Unit) }) { result, tell -> become(result, tell) }

    /** Contests of the day and duels. */
    val arena = ArenaDesk(memory, mutable, world, random, desk, newSeed, { hurryCircle.trySend(Unit) }) { result, tell -> become(result, tell) }

    /** Friends, messages, trades and parties. */
    val circle = CircleDesk(memory, mutable, world, server, network, desk, ::ask, ::identity, { hurryCircle.trySend(Unit) }, ::beginParty) { result, tell -> become(result, tell) }

    private val online = server?.let { Online(memory, it, world, clock) }
    private var shared: Shared<*, *>? = null
    private var fightLoop: Job? = null
    private var worldLoop: Job? = null
    private var circleLoop: Job? = null
    private var visible = true
    private val hurry = Channel<Unit>(Channel.CONFLATED)
    private val hurryWorld = Channel<Unit>(Channel.CONFLATED)
    private val hurryCircle = Channel<Unit>(Channel.CONFLATED)

    init {
        this.memory.open = { waits -> if (mutable.value.unsaved != waits) mutable.update { it.copy(unsaved = waits) } }
        teacher.meanings = world.content.words.values.associate { it.kana to it.meaning }
        mutable.update { it.copy(study = desk.load(), calm = memory.read(FieldDesk.CALM) != null, updates = memory.read(NO_UPDATES) == null, volume = memory.read(VOLUME)?.toIntOrNull()?.coerceIn(0, 100) ?: it.volume) }
        desk.align()
        // A hero from an older version finds what is new.
        act(world::wake)
        startWorldLoop()
        startCircleLoop()
    }

    // ---- The hero

    /** The newest save, or the one before it if the newest cannot be read. */
    private fun load(): Hero? = memory.read(Memory.HERO)?.let { Saves.read(it) ?: memory.older(Memory.HERO)?.let(Saves::read) }

    /** Every change goes through here: it is stored at once and then shown. */
    private fun become(result: Result, tell: Boolean = true) {
        val before = mutable.value.hero
        if (result.hero != before) memory.write(Memory.HERO, Saves.write(result.hero))
        mutable.update {
            it.copy(hero = result.hero, news = if (tell && result.news.isNotEmpty()) result.news else it.news, newsId = if (tell && result.news.isNotEmpty()) it.newsId + 1 else it.newsId)
        }
        if (result.hero.words != before?.words) desk.align()
    }

    private inline fun act(change: (Hero) -> Result) {
        mutable.value.hero?.let { become(change(it)) }
    }

    private fun moment() = Moment(clock())

    /** With [check], a few questions find out where the fights should begin to teach. */
    fun create(name: String, look: Look, style: Style, difficulty: Difficulty, reading: Reading, check: Boolean = false) {
        memory.name = name.trim().take(World.NAME)
        memory.write(Memory.CLOUD, null)
        val result = world.create(name, look, style, difficulty, reading)
        become(result, tell = false)
        // What somebody learned with an earlier character still counts.
        desk.align()
        mutable.update { it.copy(screen = Screen.WORLD, name = result.hero.name, talk = null, shop = null, problem = null, news = emptyList()) }
        hurryWorld.trySend(Unit)
        if (check) startCheck()
    }

    fun restyle(look: Look) {
        act { world.restyle(it, look) }
        open(Screen.HERO)
    }

    // ---- What somebody knows already

    fun startCheck() {
        val chapters = desk.teacher.lessons.chapters
        mutable.update { it.copy(screen = Screen.CHECK, check = Check(0, chapters.size, 0, desk.teacher.probe(chapters.first(), random)), problem = null) }
    }

    /** [given] is null for somebody who does not know. */
    fun checked(given: String?) {
        val c = mutable.value.check?.takeIf { !it.done } ?: return
        val teacher = desk.teacher
        val good = c.good + if (given != null && c.question.accepts(given)) 1 else 0
        val index = c.index + 1
        val passed = good >= Teacher.PROBED
        // As soon as the rest cannot change anything, the next chapter comes.
        if (!passed && good + c.questions.size - index >= Teacher.PROBED) return mutable.update { it.copy(check = c.copy(index = index, good = good, asked = c.asked + 1)) }
        val low = if (passed) c.at + 1 else c.low
        val high = if (passed) c.high else c.at
        val next = Check(low, high, 0, emptyList(), asked = c.asked + 1)
        if (next.done) {
            val study = teacher.place(mutable.value.study, low, mutable.value.day)
            desk.keep(study)
            mutable.value.hero?.let { become(world.studied(it, teacher.reached(study), fresh = false), tell = false) }
            return mutable.update { it.copy(check = next) }
        }
        // The two scripts come first. Behind them, half of what is left is skipped with every step.
        val at = if (low < 2) low else (low + high) / 2
        mutable.update { it.copy(check = next.copy(at = at, questions = teacher.probe(teacher.lessons.chapters[at], random))) }
    }

    fun closeCheck() {
        mutable.update { it.copy(check = null) }
        open(if (mutable.value.hero == null) Screen.TITLE else Screen.WORLD)
    }

    fun travel(to: String) {
        val before = mutable.value.hero?.place
        act { world.travel(it, to) }
        // Now and then somebody is on the road.
        val met = mutable.value.hero?.takeIf { it.place != before }?.let { world.encounter(it, mutable.value.now, random) }
        met?.let { become(Result(it.first), false) }
        mutable.update { it.copy(screen = Screen.WORLD, sheet = null, talk = met?.second, shop = null) }
        hurryWorld.trySend(Unit)
    }

    /** At the hour that the player sees. The real one may just have changed. */
    fun search() = act { world.search(it, mutable.value.now, random) }

    fun approach(being: String) {
        val hero = mutable.value.hero ?: return
        val now = moment()
        mutable.update { it.copy(talk = world.begin(hero, being, now), now = now, screen = Screen.WORLD, sheet = null) }
    }

    fun answer(index: Int) {
        val now = mutable.value
        val hero = now.hero ?: return
        val talk = now.talk ?: return
        val answered = world.answer(hero, talk, index, now.now)
        become(answered.result)
        if (answered.study) { leaveTalk(); return practise() }
        mutable.update {
            it.copy(
                talk = answered.next, shop = if (answered.shop) talk.being else it.shop,
                screen = if (answered.shop) Screen.SHOP else it.screen,
            )
        }
    }

    fun leaveTalk() = mutable.update { it.copy(talk = null) }
    fun learn(word: String) = act { world.learn(it, word) }
    fun wear(item: String) = act { world.wear(it, item) }
    fun takeOff(slot: Slot) = act { world.takeOff(it, slot) }
    fun eat(item: String) = act { world.eat(it, item, mutable.value.now) }
    fun drink(item: String) = act { world.drink(it, item, mutable.value.now) }
    fun discard(item: String) = act { world.discard(it, item) }
    fun raise(attribute: Attribute) = act { world.raise(it, attribute) }
    fun buy(item: String) = mutable.value.shop?.let { from -> act { world.buy(it, item, from) } } ?: Unit
    fun sell(item: String) = mutable.value.shop?.let { to -> act { world.sell(it, item, to, mutable.value.now) } } ?: Unit

    fun decide(step: String, option: String) {
        act { world.choose(it, step, option, moment()) }
        hurryWorld.trySend(Unit)
    }

    fun help(reading: Reading) = act { Result(it.copy(reading = reading)) }
    fun difficulty(value: Difficulty) = act { Result(it.copy(difficulty = value)) }

    /** [to] is a friend, or null for the companion. */
    fun give(item: String, count: Int, note: String, to: String? = null) {
        act { world.send(it, item, count, note, UUID.randomUUID().toString(), to) }
        hurryWorld.trySend(Unit)
    }

    fun unwrap(gift: Gift) {
        act { world.unwrap(it, gift) }
        hurryWorld.trySend(Unit)
    }

    fun dismissNews(id: Int) = mutable.update { if (it.newsId == id) it.copy(news = emptyList()) else it }

    // ---- Restore points

    private val pointList = ListSerializer(RestorePoint.serializer().nullable)

    private fun readPoints(): List<RestorePoint?> =
        memory.read(Memory.POINTS)?.let { runCatching { Json.decodeFromString(ListSerializer(RestorePoint.serializer().nullable), it) }.getOrNull() }
            ?.let { List(POINTS) { i -> it.getOrNull(i) } } ?: List(POINTS) { null }

    fun savePoint(slot: Int) {
        val hero = mutable.value.hero ?: return
        val label = "Level ${hero.level}, ${world.content.place(hero.place).name}"
        val points = mutable.value.points.toMutableList().also { it[slot] = RestorePoint(label, clock(), Saves.write(hero)) }
        memory.write(Memory.POINTS, Json.encodeToString(pointList, points))
        mutable.update { it.copy(points = points) }
    }

    fun canRestore(point: RestorePoint, hero: Hero): Boolean = Saves.read(point.data)?.let { world.mayRestore(hero, it) } == true

    fun restore(slot: Int) {
        val point = mutable.value.points[slot] ?: return
        val hero = mutable.value.hero ?: return
        val old = Saves.read(point.data)?.takeIf { world.mayRestore(hero, it) } ?: return
        // What was shared stays shared: the friend already has these steps.
        become(Result(old.copy(friend = old.friend?.copy(cursor = 0))), tell = false)
        mutable.update { it.copy(screen = Screen.WORLD, talk = null, shop = null, news = listOf(News.Said("You are back at: ${point.label}.")), newsId = it.newsId + 1) }
    }

    /** Leaves the friend and removes the character from this device. */
    fun startAgain() {
        val identity = memory.identity
        if (server != null && identity != null) scope.launch(network) { runCatching { server.leaveFriend(identity) } }
        forget()
    }

    /** Removes the player from the server for good, and the character from this device. */
    fun deleteAccount() {
        val s = server ?: return
        ask {
            memory.identity?.let { me -> withContext(network) { s.deleteAccount(me) } }
            forget()
        }
    }

    private fun forget() {
        listOf(Memory.HERO, Memory.POINTS, Memory.CLOUD, Memory.TICKET, Memory.STUDY_CLOUD, Memory.CONTEST).forEach { memory.write(it, null) }
        memory.session = null
        // A new character is a new player, so the old save in the cloud stays untouched.
        memory.identity = null
        stopFightLoop()
        shared = null
        // What the player has learned belongs to them and not to the character.
        mutable.update { GameState(screen = Screen.TITLE, name = memory.name, online = server != null, now = Moment(clock()), help = it.help, study = it.study.copy(running = null)) }
    }

    // ---- Moving between screens

    fun open(screen: Screen) {
        mutable.update { it.at(screen) }
        if (screen == Screen.LEARN && mutable.value.hero != null) desk.plan()
        // Whoever looks for their friends wants to know how things are now.
        if (screen == Screen.FRIENDS || screen == Screen.CONTESTS) hurryCircle.trySend(Unit)
    }

    private fun GameState.at(screen: Screen) = let { it.copy(screen = screen, sheet = null, before = if (screen == Screen.BOOK || screen == Screen.PETS) it.screen else it.before, problem = null, talk = if (screen == Screen.WORLD) it.talk else null) }

    fun sheet(sheet: Sheet?) = mutable.update { it.copy(sheet = sheet) }

    /** The back button: one step out, and never out of the game by accident. */
    fun back() {
        val now = mutable.value
        if (now.help && now.fight?.over == false) return toggleHelp()
        if (now.sheet != null) return sheet(null)
        when (now.screen) {
            Screen.FIGHT, Screen.PUZZLE, Screen.HAUL -> leaveFight()
            Screen.DELVE -> if (now.delve?.leaving == true) stayInDelve() else leaveDelve()
            // What was dug is never lost by a tap on the way back.
            Screen.DIGGING -> field.leaveShaft()
            Screen.BOOK, Screen.PETS -> open(now.before)
            // A lesson waits where it was left.
            Screen.CARDS -> if (now.cards.running) cards.stop() else open(if (now.hero == null) Screen.TITLE else Screen.PRACTICE)
            Screen.LESSON, Screen.RESULT, Screen.KNOWN, Screen.LESSONS, Screen.PRACTICE -> open(Screen.LEARN)
            Screen.LEARN -> open(Screen.JOURNAL)
            Screen.CHECK -> closeCheck()
            Screen.DARE -> desk.leaveDare()
            Screen.DARES -> open(Screen.WORLD)
            Screen.RESTYLE -> open(Screen.HERO)
            Screen.CHART -> open(Screen.KNOWN)
            Screen.PAGES -> open(Screen.PRACTICE)
            Screen.LOBBY -> cancelWaiting()
            Screen.PEOPLE, Screen.PERSON -> { circle.forgetSearch(); open(Screen.FRIENDS) }
            Screen.FRIEND -> open(if (now.circle.circle == null) Screen.WORLD else Screen.FRIENDS)
            Screen.CHAT, Screen.VISIT, Screen.TRADE -> open(Screen.PERSON)
            Screen.PARTY -> if (now.circle.party == null) open(Screen.WORLD) else circle.leaveParty()
            Screen.CONTESTS, Screen.DUELS, Screen.FEATS -> open(Screen.JOURNAL)
            Screen.CONTEST -> open(Screen.CONTESTS)
            Screen.DUEL -> leaveDuel()
            Screen.WORLD -> leaveTalk()
            Screen.POINTS, Screen.DEVICE, Screen.JOIN -> open(if (now.hero == null) Screen.TITLE else Screen.MORE)
            Screen.ME -> open(Screen.FRIENDS)
            Screen.DRAWINGS, Screen.CREATE, Screen.CLAIM -> open(if (now.hero == null) Screen.TITLE else Screen.MORE)
            else -> open(if (now.hero == null) Screen.TITLE else Screen.WORLD)
        }
    }


    // ---- Fights

    private fun ticket(): Foe? = memory.read(Memory.TICKET)?.let { id -> world.content.places.values.firstNotNullOfOrNull { p -> p.foe?.takeIf { it.id == id } } }

    /** Only for practice, wherever the hero is: standard strength, nothing to lose and nothing to win. What it teaches stays. */
    fun practise() {
        memory.write(Memory.TICKET, null)
        begin(Fight.start(newSeed(), 1), Content.STRAW, counts = false)
    }

    /** The final exam of a chapter, at standard strength and without remedies: only knowing helps. */
    fun takeExam(chapter: String) {
        memory.write(Memory.TICKET, null)
        begin(Fight.start(newSeed(), listOf(Loadout(potions = 0)), Breed.EXAM), Content.EXAM, counts = false, exam = chapter)
    }

    /** The chapter whose final exam is waiting. */
    fun waitingExam(study: Study = mutable.value.study): Chapter? = battle.ready(study)

    private fun examined(chapter: String, won: Boolean) {
        val now = mutable.value
        val (study, names) = desk.teacher.sat(now.study, chapter, won, battle.marks, now.day)
        desk.keep(study)
        val gained = if (won) names.map(::milestone) + (now.hero?.let { world.studied(it, names, fresh = true) }?.also { become(it, tell = false) }?.news.orEmpty())
        else listOf(News.Said("${battle.marks.count { it.second }} of ${battle.marks.size} answers were right.")) + names.map { News.Said("Look at this again: ${desk.teacher.lessons.lesson(it).title}") }
        mutable.update { it.copy(gained = gained) }
    }

    fun fightAlone() {
        val hero = mutable.value.hero ?: return
        val foe = world.foe(hero) ?: return
        memory.write(Memory.TICKET, foe.id)
        begin(Fight.start(newSeed(), listOf(world.loadout(hero)), Breed.of(foe.breed)), foe.id, counts = true)
    }

    private fun begin(fight: io.github.abecedapo.tabiji.rules.FightState, foe: String, counts: Boolean, exam: String? = null) {
        stopFightLoop()
        shared = null
        mutable.update { it.copy(screen = Screen.FIGHT, foe = foe, coop = null, puzzle = null, haul = null, delve = null, asking = null, told = null, practice = PracticeFight(fight), counts = counts, spoils = emptyList(), problem = null) }
        battle.begin(exam?.let(desk.teacher.lessons::chapter))
        mutable.update { it.copy(taught = emptyList(), gained = emptyList(), exam = exam) }
        pose()
    }

    /** Waits for the friend at this fight, or joins if they already wait. */
    fun fightTogether() {
        val hero = mutable.value.hero ?: return
        val foe = world.foe(hero) ?: return
        enter(foe.id) { s, id -> s.meet(id, RULES_VERSION, world.card(hero), foe.id) }
    }

    /** Follows the call of the friend, from wherever the hero is. */
    fun answerCall() {
        val id = mutable.value.friend.letter?.callsTo ?: return
        val hero = mutable.value.hero ?: return
        val puzzle = world.content.puzzles[id]
        val master = world.content.masters[id]
        val mine = isMine(id)
        val place = puzzle?.first ?: master?.first ?: world.content.foes[id]?.first ?: world.content.takeIf { mine }?.let { c -> c.place(c.cave(id).place) } ?: return
        become(world.follow(hero, place.id), tell = false)
        val here = mutable.value.hero ?: hero
        if (puzzle != null) enter(id) { s, me -> s.meet(me, rounds(puzzle.second).version, desk.card(here, lessons = true), id) }
        else if (master != null) enter(id) { s, me -> s.meet(me, HaulRounds(master.second.temper).version, world.card(here), id) }
        else if (mine) enter(id) { s, me -> s.meet(me, DelveRounds(id).version, card(here), id) }
        else enter(id) { s, me -> s.meet(me, RULES_VERSION, world.card(here), id) }
    }

    // ---- Parties and duels

    /** What the server has to know about a game: the rules it is played with, and who plays. */
    private fun version(foe: String): Int = if (foe == DuelRounds.ID) DUEL_VERSION else if (isMine(foe)) DelveRounds(foe).version else RULES_VERSION
    private fun fighter(foe: String, hero: Hero): Card = if (isMine(foe)) card(hero) else world.card(hero)

    /** The fight at this place, or one of the ways into the dark that are open here. */
    fun gatherings(hero: Hero): List<String> = listOfNotNull(world.foe(hero)?.id) + world.runs(hero)

    fun callParty(foe: String, friends: List<Person>) {
        val hero = mutable.value.hero ?: return
        if (foe == DuelRounds.ID || foe in gatherings(hero)) circle.call(foe, version(foe), fighter(foe, hero), friends)
    }

    fun duel(friend: Person) = callParty(DuelRounds.ID, listOf(friend))

    /** A guest keeps what they find, and stands again where they were when it is over. */
    fun joinCall(call: Call) {
        val hero = mutable.value.hero ?: return
        if (call.foe == DuelRounds.ID || isMine(call.foe) || call.foe in world.content.foes) circle.join(call, version(call.foe), fighter(call.foe, hero))
    }

    private fun beginParty(info: SessionInfo, identity: Identity) {
        memory.session = info
        memory.write(Memory.TICKET, info.foe?.takeIf { it in world.content.foes })
        begin(info, identity)
    }

    fun strikeDuel(move: Choice) {
        val run = mutable.value.duel ?: return
        if (run.table == null) return arena.strike(move)
        if (run.state.over || run.waiting || run.moved != null || move !in Duel.choices(run.state, run.seat)) return
        shared?.client?.move(run.table.round, move.wire)
        shared?.publish()
        hurry.trySend(Unit)
    }

    /** Whoever goes in the middle of it has lost nothing but the duel. */
    fun leaveDuel() {
        val run = mutable.value.duel
        if (run?.table != null) {
            stopFightLoop()
            shared = null
            if (run.waiting) {
                memory.session = null
                val s = server
                if (s != null) scope.launch(network) { runCatching { s.leaveParty(memory.identity ?: return@launch, run.key) } }
            }
        }
        mutable.update { it.copy(screen = if (run?.rival == null && run != null) Screen.FRIENDS else Screen.DUELS, duel = null, problem = null, canContinue = server != null && memory.session != null) }
    }

    // ---- The old mine

    private fun isMine(id: String?): Boolean = id?.substringBefore('.') in Delve.ROUTES

    fun delveAlone(id: String) {
        val hero = mutable.value.hero ?: return
        if (id !in world.runs(hero)) return
        stopFightLoop()
        shared = null
        val seed = newSeed()
        val start = DelveRounds(id).start(seed, listOf(card(hero)))
        mutable.update { it.copy(screen = Screen.DELVE, delve = DelveRun(id, start, "solo.$id.$seed"), puzzle = null, haul = null, coop = null, practice = null, asking = null, told = null, counts = true, spoils = emptyList(), problem = null) }
        battle.begin()
        mutable.update { it.copy(delve = it.delve?.copy(entered = start.twists.isEmpty()), taught = emptyList(), gained = emptyList(), exam = null) }
        pose()
    }

    fun delveTogether(id: String) {
        val hero = mutable.value.hero ?: return
        if (id !in world.runs(hero)) return
        enter(id) { s, me -> s.meet(me, DelveRounds(id).version, card(hero), id) }
    }

    /** A move is a number in a chamber, or what somebody does in a fight. */
    fun delve(move: String) {
        val run = mutable.value.delve ?: return
        if (run.state.over || run.seat !in run.state.seats || run.moved != null) return
        if (run.table != null) {
            shared?.client?.move(run.table.round, move)
            shared?.publish()
            hurry.trySend(Unit)
            return
        }
        val turn = DelveRounds(run.id).resolve(run.state, mapOf(0 to move))
        // A new enemy begins without the mistakes of the last one.
        mutable.update { it.copy(delve = run.copy(state = turn.state, turns = run.turns + turn), asking = null, told = it.told?.takeIf { run.state.fight != null }) }
        if (run.state.fight == null) {
            battle.begin()
            mutable.update { it.copy(taught = emptyList(), gained = emptyList(), exam = null) }
        }
        pose()
        if (turn.state.over) reward(run.copy(state = turn.state), run.key)
    }

    fun enterDelve() = mutable.update { it.copy(delve = it.delve?.copy(entered = true)) }

    /** The way back out of the mine is long, so one tap only asks. */
    fun leaveDelve() {
        val run = mutable.value.delve ?: return leaveFight()
        if (run.state.over || run.leaving) leaveFight() else mutable.update { it.copy(delve = run.copy(leaving = true)) }
    }

    fun stayInDelve() = mutable.update { it.copy(delve = it.delve?.copy(leaving = false)) }

    private fun reward(run: DelveRun, key: String, tell: Boolean = false) {
        val hero = mutable.value.hero ?: return
        val me = run.me
        val result = world.afterDelve(hero, run.id, key, run.state.end ?: return, run.state.loot.filter { it.seat == run.seat }.map { it.loot }, run.state.at, me.loadout.potions - me.potions, moment(), random, run.fought)
        if (result.hero == hero) return
        become(result, tell)
        mutable.update { it.copy(spoils = result.news) }
        hurryWorld.trySend(Unit)
    }

    // ---- The master of the lake

    fun haulAlone() {
        val hero = mutable.value.hero ?: return
        val master = world.master(hero) ?: return
        stopFightLoop()
        shared = null
        val seed = newSeed()
        mutable.update { it.copy(screen = Screen.HAUL, haul = HaulRun(master, Haul.start(seed, master.temper, 1), "solo.${master.id}.$seed"), puzzle = null, delve = null, coop = null, practice = null, counts = true, spoils = emptyList(), problem = null) }
    }

    fun haulTogether() {
        val hero = mutable.value.hero ?: return
        val master = world.master(hero) ?: return
        enter(master.id) { s, id -> s.meet(id, HaulRounds(master.temper).version, world.card(hero), master.id) }
    }

    fun haul(hand: Hand) {
        val run = mutable.value.haul ?: return
        if (run.haul.over || !run.holds) return
        if (run.table != null) {
            shared?.client?.move(run.table.round, "${hand.ordinal}")
            shared?.publish()
            hurry.trySend(Unit)
            return
        }
        val turn = HaulRounds(run.master.temper).resolve(run.haul, mapOf(0 to "${hand.ordinal}"))
        mutable.update { it.copy(haul = run.copy(haul = turn.state, turns = run.turns + turn)) }
        if (turn.state.over) reward(run.master, run.key, turn.state.landed)
    }

    private fun reward(master: Master, key: String, landed: Boolean) {
        val hero = mutable.value.hero ?: return
        val result = world.afterMaster(hero, master, key, landed, moment())
        if (result.hero == hero) return
        become(result, tell = false)
        mutable.update { it.copy(spoils = result.news) }
        hurryWorld.trySend(Unit)
    }

    // ---- Reading puzzles

    private fun rounds(puzzle: Puzzle) = CrossingRounds(desk.teacher.lessons, puzzle.script)
    private fun card(hero: Hero) = desk.card(hero, lessons = true)

    /** Whether the hero can read any of its signs. Without that, somebody else has to read. */
    fun canRead(puzzle: Puzzle): Boolean = desk.teacher.lessons.chapter(puzzle.script).lessons.any { it.id in mutable.value.study.lessons }

    fun solveAlone() {
        val hero = mutable.value.hero ?: return
        val puzzle = world.puzzle(hero)?.takeIf(::canRead) ?: return
        stopFightLoop()
        shared = null
        val start = rounds(puzzle).start(newSeed(), listOf(card(hero)))
        mutable.update { it.copy(screen = Screen.PUZZLE, puzzle = PuzzleRun(puzzle, start), haul = null, delve = null, coop = null, practice = null, counts = true, spoils = emptyList(), problem = null) }
    }

    fun solveTogether() {
        val hero = mutable.value.hero ?: return
        val puzzle = world.puzzle(hero) ?: return
        enter(puzzle.id) { s, id -> s.meet(id, rounds(puzzle).version, card(hero), puzzle.id) }
    }

    /** [sign] is the position from the left. */
    fun follow(sign: Int) {
        val run = mutable.value.puzzle ?: return
        if (run.state.over || !run.reads) return
        if (run.table != null) {
            shared?.client?.move(run.table.round, "$sign")
            shared?.publish()
            hurry.trySend(Unit)
            return
        }
        val turn = rounds(run.puzzle).resolve(run.state, mapOf(0 to "$sign"))
        desk.read(turn.junction.target, turn.good)
        mutable.update { it.copy(puzzle = run.copy(state = turn.state, turns = run.turns + turn)) }
        if (turn.state.over) reward(run.puzzle, "solo.${run.puzzle.id}.${run.state.seed}", turn.state.slips)
    }

    private fun reward(puzzle: Puzzle, key: String, slips: Int) {
        val hero = mutable.value.hero ?: return
        val result = world.afterPuzzle(hero, puzzle, key, slips, moment())
        if (result.hero == hero) return
        become(result, tell = false)
        mutable.update { it.copy(spoils = result.news) }
        hurryWorld.trySend(Unit)
    }

    private fun stranger(): Card? = mutable.value.hero?.let { world.card(it).copy(loadout = Loadout()) }

    /** The quick fight from version 0.3: a code for one fight, standard strength, no rewards. */
    fun invite() = enter(null) { s, id -> s.create(id, RULES_VERSION, size = 2, fighter = stranger()) }
    fun join(code: String) = enter(null) { s, id -> s.join(id, code.trim().uppercase(), RULES_VERSION, stranger()) }

    fun resume() {
        val info = memory.session ?: return
        val identity = memory.identity ?: return
        begin(info, identity)
    }

    fun rename(name: String) {
        memory.name = name.take(World.NAME)
        mutable.update { it.copy(name = memory.name) }
    }

    /** Leaves the lobby. The invitation ends with it. */
    fun cancelWaiting() {
        memory.session = null
        leaveFight()
    }

    fun leaveFight() {
        val now = mutable.value
        stopFightLoop()
        shared = null
        val fight = now.practice?.state
        // Whoever walks out of the mine alone keeps everything, and is paid like somebody who turned back.
        // In the middle of a fight one can only run, and half of the find stays below.
        now.delve?.takeIf { it.table == null && !it.state.over }?.let { run ->
            val s = run.state
            val f = s.fight
            val kept = if (f == null) s else s.copy(loot = s.loot.take((s.loot.size + 1) / 2), party = s.party.map { p -> p.copy(potions = f.fighters[p.seat].potions) })
            reward(run.copy(state = kept.copy(end = if (f == null) DelveEnd.LEFT else DelveEnd.FELL)), run.key, tell = true)
        }
        // Running away alone costs what was drunk so far and nothing else.
        if (fight != null && now.counts && !fight.over) {
            val used = fight.fighters[0].let { it.loadout.potions - it.potions }
            act { world.flee(it, used) }
        }
        mutable.update {
            it.copy(
                screen = if (it.hero == null) Screen.TITLE else Screen.WORLD, problem = null, busy = false,
                coop = null, practice = null, puzzle = null, haul = null, delve = null, asking = null, told = null, exam = null, counts = false, spoils = emptyList(), canContinue = server != null && memory.session != null,
            )
        }
    }

    fun again() = mutable.value.let { s -> if (s.counts) fightAlone() else if (s.exam != null) takeExam(s.exam) else practise() }

    fun volume(percent: Int) {
        val now = percent.coerceIn(0, 100)
        if (now == mutable.value.volume) return
        memory.write(VOLUME, "$now")
        mutable.update { it.copy(volume = now) }
    }

    fun updates(on: Boolean) {
        memory.write(NO_UPDATES, if (on) null else "1")
        mutable.update { it.copy(updates = on) }
    }

    fun toggleHelp() {
        mutable.update { it.copy(help = !it.help) }
    }

    /** Asks the next question of the fight, unless something still waits to be read. */
    private fun pose() {
        val s = mutable.value
        val fight = s.fight?.takeIf { !it.over } ?: return
        val turn = s.fightTurn ?: return
        if (s.asking?.turn == turn || s.told?.waits == true || s.fightSeat !in fight.activeSeats || s.answered) return
        if (s.coop?.playing == false || s.delve?.table?.playing == false) return
        mutable.update { it.copy(asking = battle.ask(s.study, s.day, fight, s.fightSeat, turn, s.calm, s.table != null)) }
    }

    /** The clock of the open question is nearly down. */
    fun late() = mutable.update { it.copy(asking = it.asking?.copy(late = true)) }

    /** The answer to the open question. [given] is null if the time ran out. */
    fun answer(given: String?) {
        val now = mutable.value
        val asking = now.asking ?: return
        if (now.fightTurn != asking.turn) return
        val q = asking.question
        val (study, verdict) = if (q.card.isEmpty()) now.study to Verdict(given == q.right, given.orEmpty(), q.right, if (given == q.right || asking.blind) null else "${q.prompt} ${q.right}.") else desk.teacher.answered(now.study, q, given.orEmpty(), now.day)
        val (after, reached) = battle.answered(asking, verdict.good, study, now.day)
        desk.keep(after)
        if (verdict.good && now.counts) now.hero?.let { become(world.spoken(it), tell = false) }
        val gained = mutable.value.hero?.takeIf { reached.isNotEmpty() }?.let { world.studied(it, reached, fresh = true) }?.also { become(it, tell = false) }?.news.orEmpty()
        if (verdict.good && q.card.isNotEmpty()) desk.practise(q)
        val deed = if (asking.strikes) (if (verdict.good) Deed.HIT else Deed.MISS) else if (!verdict.good) Deed.OPEN else if (asking.late) Deed.GRAZE else Deed.BLOCK
        mutable.update { it.copy(asking = null, told = Told(q, verdict, deed, asking.turn), taught = it.taught + listOfNotNull(asking.challenge.teach), gained = it.gained + reached.map(::milestone) + gained) }
        send(deed)
        pose()
    }

    /** What was finished, in the words of the game. */
    private fun milestone(id: String): News = desk.teacher.lessons.let { l ->
        News.Said(if (id.startsWith("chapter.")) "Chapter finished: ${l.chapter(id.substringAfter('.')).title}" else "Lesson finished: ${l.lesson(id.substringAfter('.')).title}")
    }

    /** The explanation was read. Now the question comes, and only now its clock. */
    fun understood() = mutable.update { it.copy(asking = it.asking?.copy(teaches = false)) }

    /** A remedy instead of an answer. */
    fun drink() {
        val now = mutable.value
        if (now.asking?.strikes != true || now.fight?.fighters?.get(now.fightSeat)?.canDrink != true) return
        mutable.update { it.copy(asking = null, told = null) }
        send(Deed.DRINK)
        pose()
    }

    /** The mistake was read, and the fight goes on. */
    fun goOn() {
        mutable.update { it.copy(told = it.told?.copy(read = true)) }
        pose()
    }

    private fun send(deed: Deed) {
        val now = mutable.value
        if (now.delve != null) return delve(deed.wire)
        now.practice?.let { p ->
            if (p.state.over) return
            val result = Fight.resolve(p.state, mapOf(0 to deed))
            mutable.update { it.copy(practice = PracticeFight(result.state, p.results + result)) }
            if (result.state.over) now.exam?.let { examined(it, result.state.outcome == Outcome.WON) } ?: desk.fought()
            if (result.state.over && now.counts) settle("solo.${p.state.seed}", result.state.outcome, 0)
            return
        }
        val active = shared ?: return
        active.client.move(now.coop?.round ?: return, deed.wire)
        active.publish()
        hurry.trySend(Unit)
    }

    /** Pays for a finished fight. The key makes sure that it happens once, even after a restart. */
    private fun settle(key: String, outcome: Outcome, seat: Int) {
        val now = mutable.value
        val hero = now.hero ?: return
        val foe = ticket() ?: return
        val me = (now.practice?.state ?: now.coop?.fight)?.fighters?.getOrNull(seat) ?: return
        val result = world.afterFight(hero, foe, key, outcome, me.loadout.potions - me.potions, moment(), random)
        if (result.hero == hero) return
        become(result, tell = false)
        mutable.update { it.copy(spoils = result.news) }
        hurryWorld.trySend(Unit)
    }

    private fun enter(foe: String?, call: (GameServer, Identity) -> SessionInfo) {
        val s = server ?: return
        ask {
            val identity = identity(s)
            val info = withContext(network) { call(s, identity) }
            memory.session = info
            memory.write(Memory.TICKET, foe)
            begin(info, identity)
        }
    }

    private suspend fun identity(s: GameServer): Identity =
        memory.identity ?: withContext(network) { s.register(mutable.value.hero?.name ?: memory.name.ifBlank { "Traveller" }) }.also { memory.identity = it }

    /** One request at a time, with an explanation when it fails. */
    private fun ask(request: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, problem = null) }
        scope.launch {
            val problem = try {
                request()
                null
            } catch (e: SessionException) {
                if (e.reason == SessionException.Reason.NOT_ALLOWED && mutable.value.hero == null) memory.identity = null
                explain(e.reason)
            } catch (_: IOException) {
                "No connection. Check the internet and try again."
            }
            mutable.update { it.copy(busy = false, problem = problem) }
        }
    }

    /** One device's side of a shared game, and what to do with it. */
    private class Shared<S, R>(val client: CoopClient<S, R>, val show: (CoopView<S, R>) -> Unit, val done: (CoopView<S, R>) -> Unit) {
        fun publish() = show(client.view())
    }

    private fun begin(info: SessionInfo, identity: Identity) {
        val s = server ?: return
        stopFightLoop()
        val puzzle = world.content.puzzles[info.foe]?.second
        val master = world.content.masters[info.foe]?.second
        val foe = world.content.foes[info.foe]?.second
        val mine = info.foe?.takeIf(::isMine)
        if (info.foe == DuelRounds.ID) return beginDuel(info, identity, s)
        battle.begin()
        mutable.update { it.copy(taught = emptyList(), gained = emptyList(), exam = null) }
        mutable.update { it.copy(screen = Screen.LOBBY, duel = null, foe = foe?.id ?: "boar", coop = null, puzzle = null, haul = null, delve = null, asking = null, told = null, practice = null, counts = puzzle != null || master != null || mine != null || ticket() != null, spoils = emptyList(), problem = null) }
        shared = if (puzzle != null) Shared(
            CoopClient(s, identity, info, rounds(puzzle)),
            show = { v -> mutable.update { it.copy(puzzle = PuzzleRun(puzzle, v.state, v.results, v.info.seat, v), screen = if (v.playing && it.screen == Screen.LOBBY) Screen.PUZZLE else it.screen) } },
            done = { v ->
                if ("fight.${info.sessionId}" !in mutable.value.hero?.claimed.orEmpty()) v.results.filter { it.reader == info.seat }.forEach { desk.read(it.junction.target, it.good) }
                reward(puzzle, info.sessionId, v.state.slips)
            },
        ) else if (master != null) Shared(
            CoopClient(s, identity, info, HaulRounds(master.temper)),
            show = { v -> mutable.update { it.copy(haul = HaulRun(master, v.state, info.sessionId, v.results, v.info.seat, v), screen = if (v.playing && it.screen == Screen.LOBBY) Screen.HAUL else it.screen) } },
            done = { v -> reward(master, info.sessionId, v.state.landed) },
        ) else if (mine != null) Shared(
            CoopClient(s, identity, info, DelveRounds(mine)),
            show = { v -> mutable.update { it.copy(delve = DelveRun(mine, v.state, info.sessionId, v.results, v.info.seat, v, it.delve?.entered == true && it.delve.key == info.sessionId && it.screen == Screen.DELVE || v.state.twists.isEmpty() || v.results.isNotEmpty(), it.delve?.leaving == true && !v.over), asking = it.asking?.takeIf { a -> a.turn == v.state.turn && v.myMove == null }, told = it.told?.takeIf { v.state.fight != null }, screen = if (v.playing && it.screen == Screen.LOBBY) Screen.DELVE else it.screen) }; pose() },
            done = { v -> reward(DelveRun(mine, v.state, info.sessionId, v.results, v.info.seat, v), info.sessionId) },
        ) else Shared(
            CoopClient(s, identity, info, FightRounds(Breed.of(foe?.breed ?: "boar"))),
            show = { v -> mutable.update { it.copy(coop = v, asking = it.asking?.takeIf { a -> a.turn == v.fight.round && v.myMove == null }, screen = if (v.playing && it.screen == Screen.LOBBY) Screen.FIGHT else it.screen) }; pose() },
            done = { v -> desk.fought(); if (mutable.value.counts) settle(info.sessionId, v.fight.outcome, info.seat) },
        )
        shared?.publish()
        startFightLoop()
    }

    private fun beginDuel(info: SessionInfo, identity: Identity, s: GameServer) {
        fun run(v: CoopView<DuelState, DuelRound>) = DuelRun(v.state, null, v.members.firstOrNull { it.seat != v.info.seat }?.name ?: "Your friend", info.sessionId, v.results, v.info.seat, v, mutable.value.duel?.news.orEmpty())
        val duel = Shared(CoopClient(s, identity, info, DuelRounds()), show = { v -> mutable.update { it.copy(duel = run(v)) } }, done = { v -> arena.pay(run(v)) })
        mutable.update { it.copy(screen = Screen.DUEL, coop = null, puzzle = null, haul = null, delve = null, asking = null, told = null, practice = null, duel = null, counts = false, spoils = emptyList(), problem = null) }
        shared = duel
        duel.publish()
        startFightLoop()
    }

    private fun startFightLoop() {
        val active = shared ?: return
        if (!visible || fightLoop?.isActive == true) return
        fightLoop = scope.launch { play(active) }
    }

    private suspend fun <S, R> play(active: Shared<S, R>) {
        var extra = 0
        while (currentCoroutineContext().isActive) {
            val view = withContext(network) { active.client.tick() }
            if (shared !== active) return
            active.show(view)
            if (view.over) {
                if (extra == 0) active.done(view)
                // After the last round, stay a little longer so both devices can compare results.
                if (++extra > AFTERTIME) {
                    memory.session = null
                    return
                }
            }
            withTimeoutOrNull(PAUSE_MS) { hurry.receive() }
        }
    }

    private fun stopFightLoop() {
        // The rewards of a finished game are paid, so there is nothing to come back to.
        if (shared?.client?.view()?.over == true) memory.session = null
        fightLoop?.cancel()
        fightLoop = null
    }

    // ---- The friend, gifts and the cloud

    fun inviteFriend() {
        val s = server ?: return
        ask {
            val identity = identity(s)
            val code = withContext(network) { s.inviteFriend(identity) }
            mutable.update { it.copy(friend = it.friend.copy(code = code)) }
            // From now on the friend can arrive at any moment.
            hurryWorld.trySend(Unit)
        }
    }

    fun acceptFriend(code: String) {
        val s = server ?: return
        ask {
            val identity = identity(s)
            withContext(network) { s.acceptFriend(identity, code.trim().uppercase()) }
            hurryWorld.trySend(Unit)
        }
    }

    fun leaveFriend() {
        val s = server ?: return
        ask {
            withContext(network) { s.leaveFriend(identity(s)) }
            act { world.part(it) }
            mutable.update { it.copy(friend = FriendView(connected = true)) }
        }
    }

    /** Asks the friend how they remember a sign. */
    fun askFriend(card: String) = help { s, me -> s.askHelp(me, UUID.randomUUID().toString(), card) }
    fun explain(help: Help, text: String) = help { s, me -> s.answerHelp(me, help.id, text) }

    /** For both, if the friend is there. Otherwise for this device alone. */
    fun startTimer(minutes: Int) {
        if (mutable.value.hero?.friend == null || !mutable.value.friend.connected) desk.startTimer(minutes)
        else help { s, me -> s.startTimer(me, minutes) }
    }

    fun stopTimer() {
        val shared = mutable.value.timer?.shared == true
        desk.stopTimer()
        if (shared) help { s, me -> s.stopTimer(me) }
    }

    private fun help(call: (GameServer, Identity) -> Unit) {
        val s = server ?: return
        ask {
            val me = identity(s)
            withContext(network) { call(s, me) }
            hurryWorld.trySend(Unit)
        }
    }

    fun inviteDevice() {
        val s = server ?: return
        ask {
            val code = withContext(network) {
                online?.upload(mutable.value.hero, mutable.value.study)
                s.inviteDevice(memory.identity ?: throw IOException("Not registered yet"))
            }
            mutable.update { it.copy(deviceCode = code) }
        }
    }

    /** Continues a character from another device on this one. */
    fun claim(code: String) = arrive { it.claimDevice(code.trim().uppercase()) }

    /** The same with the long code that somebody once wrote down, for the day when the old device is gone. */
    fun recover(code: String) = arrive { it.recover(code) }

    private fun arrive(call: (GameServer) -> Identity) {
        val s = server ?: return
        ask {
            val identity = withContext(network) { call(s) }
            val save = withContext(network) { s.getSave(identity, 0) }
            val hero = save?.data?.let(Saves::read) ?: throw SessionException(SessionException.Reason.OTHER_VERSION)
            memory.identity = identity
            memory.write(Memory.CLOUD, Json.encodeToString(CloudMark.serializer(), CloudMark(save.revision, save.data.hashCode())))
            memory.write(Memory.STUDY_CLOUD, null)
            online?.lookAgain()
            memory.name = hero.name
            become(Result(hero), tell = false)
            mutable.update { it.copy(screen = Screen.WORLD, name = hero.name) }
            hurryWorld.trySend(Unit)
            hurryCircle.trySend(Unit)
        }
    }

    /** [mine] keeps the game of this device, otherwise the other one replaces it. */
    fun solve(mine: Boolean) {
        val s = server ?: return
        val conflict = mutable.value.conflict ?: return
        ask {
            val hero = mutable.value.hero
            if (mine) {
                memory.write(Memory.CLOUD, Json.encodeToString(CloudMark.serializer(), CloudMark(conflict.revision, 0)))
                withContext(network) { online?.upload(hero, mutable.value.study) }
            } else {
                val save = withContext(network) { s.getSave(identity(s), 0) }
                val other = save?.data?.let(Saves::read) ?: throw SessionException(SessionException.Reason.OTHER_VERSION)
                memory.write(Memory.CLOUD, Json.encodeToString(CloudMark.serializer(), CloudMark(save.revision, save.data.hashCode())))
                become(Result(other), tell = false)
            }
            mutable.update { it.copy(conflict = null, screen = Screen.WORLD, talk = null, shop = null) }
        }
    }

    /** Polling stops while the app is in the background, and starts again when it returns. */
    fun setVisible(value: Boolean) {
        if (visible == value) return
        visible = value
        // Somebody may have made room meanwhile, and nobody should leave with something unwritten.
        saveAgain()
        if (value) {
            online?.lookAgain()
            startFightLoop()
            startWorldLoop()
            startCircleLoop()
        } else {
            fightLoop?.cancel()
            fightLoop = null
            worldLoop?.cancel()
            worldLoop = null
            circleLoop?.cancel()
            circleLoop = null
            val hero = mutable.value.hero
            if (mutable.value.conflict == null) scope.launch(network) { runCatching { online?.upload(hero, mutable.value.study) } }
        }
    }

    /** Writes what did not fit before. */
    fun saveAgain() {
        if (mutable.value.unsaved) memory.retry()
    }

    /** Copies the save to the server before the program ends. Waits a moment for it, but not forever. */
    fun farewell() {
        val hero = mutable.value.hero ?: return
        val cloud = online ?: return
        if (mutable.value.conflict != null) return
        Thread { runCatching { cloud.upload(hero, mutable.value.study) } }.apply { isDaemon = true; start(); join(2500) }
    }

    private fun startWorldLoop() {
        if (worldLoop?.isActive == true) return
        worldLoop = scope.launch {
            while (isActive) {
                mutable.update { it.copy(now = moment()) }
                mutable.value.hero?.let { h -> world.digest(h, moment()).let { if (it != h) become(Result(it), tell = false) } }
                desk.checkTimer()
                val now = mutable.value
                val hero = now.hero
                // A shared fight has its own talk with the server and should not wait for this one. A puzzle has no hurry.
                val fighting = (now.coop ?: now.duel?.table)?.let { it.playing && !it.over } == true
                if (online != null && hero != null && now.conflict == null && !fighting) meetServer(online, hero)
                val expecting = mutable.value.friend.code != null || mutable.value.hero?.friend != null
                withTimeoutOrNull(if (expecting) FRIEND_PAUSE_MS else ALONE_PAUSE_MS) { hurryWorld.receive() }
            }
        }
    }

    /** Friends are asked after less often than the companion, and by a loop of their own, so that neither waits for the other. */
    private fun startCircleLoop() {
        if (server == null || circleLoop?.isActive == true) return
        circleLoop = scope.launch {
            var next = 0L
            while (isActive) {
                val now = mutable.value
                val playing = now.table?.let { it.playing && !it.over } == true
                if (now.circle.party != null) circle.watchParty()
                // With two things to look after, the slower one does not hold up the faster one.
                if (now.hero != null && now.conflict == null && !playing && clock() >= next) {
                    circle.meet()
                    next = clock() + circle.pause
                }
                val wait = if (mutable.value.circle.party != null) PAUSE_MS else (next - clock()).coerceIn(PAUSE_MS, circle.pause)
                if (withTimeoutOrNull(wait) { hurryCircle.receive() } != null) next = 0
            }
        }
    }

    /** One round with the server. The hero may change while it runs, so its answers are applied to the newest one. */
    private suspend fun meetServer(online: Online, hero: Hero) {
        val talk = withContext(network) { online.talk(hero, mutable.value.friend.gifts, mutable.value.friend.letter?.helps.orEmpty(), desk.card(hero), mutable.value.study) }
        when (talk) {
            is Online.Talk.Offline -> mutable.update { it.copy(friend = it.friend.copy(connected = false)) }
            is Online.Talk.Newer -> {
                become(Result(talk.hero), tell = false)
                mutable.update { it.copy(talk = null, shop = null, screen = if (it.screen == Screen.SHOP) Screen.WORLD else it.screen) }
            }
            is Online.Talk.Diverged -> mutable.update { it.copy(conflict = talk.conflict) }
            is Online.Talk.Heard -> {
                val newest = mutable.value.hero ?: return
                var result = world.absorb(talk.delivered.fold(newest, world::arrived), talk.report, talk.post.letter, moment())
                if (newest.friend == null && result.hero.friend != null) result = result.copy(news = listOf(News.Said("You and ${result.hero.friend?.name} travel together now.")) + result.news)
                if (newest.friend != null && talk.post.letter == null) result = result.copy(news = result.news + News.Said("${newest.friend?.name} travels alone now."))
                talk.refused.forEach { id -> world.returned(result.hero, id).let { if (it.hero != result.hero) result = Result(it.hero, result.news + News.Said("A gift came back, because you are not friends any more.") + it.news) } }
                become(result)
                mutable.update {
                    it.copy(friend = FriendView(talk.post.letter, talk.post.gifts, if (result.hero.friend == null) it.friend.code else null, connected = true))
                }
                talk.study?.let { desk.keep(Study.merge(mutable.value.study, it)); desk.align() }
                talk.post.letter?.let { l ->
                    desk.hear(l.helps, l.friend.name)
                    l.timer?.let { desk.join(it.minutes, clock() + it.leftSeconds * 1000L) }
                }
                // The friend stopped the timer.
                if (mutable.value.timer?.shared == true && talk.post.letter?.timer == null) desk.stopTimer()
                // A new friendship starts empty. Its first steps come with the next question.
                if (newest.friend?.duo != result.hero.friend?.duo && result.hero.friend != null) hurryWorld.trySend(Unit)
            }
        }
    }

    private fun explain(reason: SessionException.Reason): String = when (reason) {
        SessionException.Reason.CODE_NOT_FOUND -> "Nothing has this code. Check it, or ask for a new one."
        SessionException.Reason.SESSION_FULL -> "Two players already use this code. Ask for a new one."
        SessionException.Reason.OTHER_VERSION -> "Your versions differ. Both games need the newest Tabiji."
        SessionException.Reason.TOO_MANY -> "That was a lot in a short time. Try again later."
        SessionException.Reason.OWN_CODE -> "This is your own code. Your friend has to enter it."
        SessionException.Reason.ALREADY_PAIRED -> "You already travel with somebody."
        SessionException.Reason.NO_FRIEND -> "Nobody is there any more."
        SessionException.Reason.BAD_NAME -> "Three to sixteen small letters, numbers or underlines, with a letter first. A few names are kept free."
        SessionException.Reason.NAME_TAKEN -> "Somebody has this name already."
        SessionException.Reason.TOO_SOON -> "You can change this name once in thirty days."
        SessionException.Reason.NOT_ALLOWED -> "The server does not know this device. Try once more."
        SessionException.Reason.UNKNOWN -> "The server refused. Update the game, then try again."
    }

    companion object {
        const val NO_UPDATES = "updates.off"
        const val VOLUME = "volume"
        const val PAUSE_MS = 1000L
        const val FRIEND_PAUSE_MS = 4000L
        const val ALONE_PAUSE_MS = 20_000L
        const val AFTERTIME = 15
        const val POINTS = 3
    }
}
