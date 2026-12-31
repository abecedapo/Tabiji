package io.github.abecedapo.tabiji

import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.FileStore
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.readable
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.Deed
import io.github.abecedapo.tabiji.learn.Grade
import io.github.abecedapo.tabiji.learn.Fsrs
import io.github.abecedapo.tabiji.world.dared
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.learn.Standing
import io.github.abecedapo.tabiji.learn.DareLevel
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Signal
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tracking
import io.github.abecedapo.tabiji.session.FlakyTransport
import io.github.abecedapo.tabiji.session.InMemoryServer
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.CRUMBS
import io.github.abecedapo.tabiji.world.Done
import io.github.abecedapo.tabiji.world.Kind
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.Saves
import io.github.abecedapo.tabiji.world.Station
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.atHome
import io.github.abecedapo.tabiji.world.awaits
import io.github.abecedapo.tabiji.world.baits
import io.github.abecedapo.tabiji.world.beds
import io.github.abecedapo.tabiji.world.canAdd
import io.github.abecedapo.tabiji.world.brews
import io.github.abecedapo.tabiji.world.canBrew
import io.github.abecedapo.tabiji.world.canBuild
import io.github.abecedapo.tabiji.world.canCook
import io.github.abecedapo.tabiji.world.canDig
import io.github.abecedapo.tabiji.world.canFish
import io.github.abecedapo.tabiji.world.canGather
import io.github.abecedapo.tabiji.world.canOrder
import io.github.abecedapo.tabiji.world.canTrack
import io.github.abecedapo.tabiji.world.enough
import io.github.abecedapo.tabiji.world.growing
import io.github.abecedapo.tabiji.world.harvest
import io.github.abecedapo.tabiji.world.knows
import io.github.abecedapo.tabiji.world.master
import io.github.abecedapo.tabiji.world.offers
import io.github.abecedapo.tabiji.world.open
import io.github.abecedapo.tabiji.world.orders
import io.github.abecedapo.tabiji.world.pick
import io.github.abecedapo.tabiji.world.plans
import io.github.abecedapo.tabiji.world.rested
import io.github.abecedapo.tabiji.world.runs
import io.github.abecedapo.tabiji.world.shy
import io.github.abecedapo.tabiji.world.stalls
import io.github.abecedapo.tabiji.world.station
import io.github.abecedapo.tabiji.world.treats
import java.io.File
import java.nio.file.Files
import java.util.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class ControllerTest : Players() {
    @Test
    fun `two players meet, share a task and see each other`() = runTest {
        val server = InMemoryServer()
        val (a, b) = pair(server)
        assertEquals("Bor", a.hero.friend!!.name)
        assertEquals("Ana", b.hero.friend!!.name)
        assertTrue(a.now.friendHere && b.now.friendHere)
        assertNull(a.now.friend.code)
        a.approach("haru"); a.answer(0); a.answer(0); a.answer(0); a.answer(0)
        assertTrue("boar.elder" in a.hero.doneSteps)
        wait(10_000, server)
        assertEquals("Ana", b.hero.done.first { it.step == "boar.elder" }.by)
        a.travel("forge"); wait(10_000, server)
        assertEquals("forge", b.now.friend.letter!!.friend.place)
        assertFalse(b.now.friendHere)
        b.setVisible(false); wait(60_000, server)
        assertFalse("someone who put the game away is not there", a.now.friendAwake)
    }

    /** Learns with taps only: whatever is on the page, then what is due, then what is new. An [expert] goes straight to the exam. */
    private fun Controller.study(random: Random, expert: Boolean, taps: Int = 12) = repeat(taps) {
        val now = state.value
        if (now.screen == Screen.RESULT) return back()
        val quiz = now.study.running
        if (now.screen != Screen.LESSON || quiz == null) {
            val today = desk.teacher.today(now.study, now.day)
            val chapter = desk.teacher.lessons.chapters.firstOrNull { !desk.teacher.passed(now.study, it.id) }
            val page = desk.teacher.readable(now.study).firstOrNull { it.id !in now.study.pages }
            when {
                quiz != null -> desk.goOn()
                page != null && random.nextInt(3) > 0 -> desk.startStory(page.id)
                today.due > 0 -> desk.startReview()
                chapter == null -> return open(Screen.WORLD)
                expert || today.next == null || desk.teacher.lessons.chapterOf(today.next!!.id) != chapter -> desk.startExam(chapter.id)
                else -> desk.startLesson(today.next!!.id, random.nextBoolean())
            }
            return@repeat
        }
        val q = (quiz.page as? Page.Asked)?.question
        if (q == null || quiz.verdict != null) desk.next()
        else desk.answer(if (random.nextInt(12) > 0 || q.options.isEmpty()) q.right else q.options[random.nextInt(q.options.size)])
    }

    private fun Controller.solve(random: Random) {
        val run = state.value.puzzle ?: return
        if (run.state.over) return leaveFight()
        // Nobody waits forever for a friend who is somewhere else.
        if (run.table?.members?.any { it.seat != run.seat && it.idleSeconds > 25 } == true) return leaveFight()
        val right = run.state.junction.signs.indexOf(run.state.junction.target)
        if (run.reads && run.table?.myMove == null) follow(if (random.nextInt(5) == 0) random.nextInt(3) else right)
    }

    /** Wears enough things from a bench or a forge for the way down. */
    private fun ready(hero: Hero) = hero.worn.values.count { own(it) } >= 4
    private fun better(hero: Hero, item: String) = world.compare(hero, item).let { (a, b) -> 2 * b.attack + b.defense + b.health > 2 * a.attack + a.defense + a.health }

    /** Where the tasks of the last regions send people without a mark on the map. */
    private val told = mapOf("fire.gifts" to listOf("lanterns", "kettle", "ashgate"), "names.ask" to listOf("harbour", "forum", "temple", "kettle"), "names.star" to listOf("ashfield", "ashgate"), "names.make" to listOf("ashgate", "ashfield", "crater"), "lantern.make" to listOf("beach", "home", "lanterns"))
    private fun own(item: String) = item.substringBefore('_') in world.content.recipes.values.map { it.makes }

    private fun Random.kotlin() = kotlin.random.Random(nextLong())

    /** Fishing, gathering, building and the big catch, with taps only. */
    private fun Controller.outside(random: Random) {
        val now = state.value
        val hero = now.hero ?: return
        when (now.screen) {
            Screen.FISHING -> {
                val run = now.fishing!!
                when {
                    run.question != null -> if (run.verdict != null) field.goOn() else field.answer(run.question!!.options[random.nextInt(run.question!!.options.size)])
                    run.landed -> { field.land(random.nextInt(4) > 0); if (state.value.fishing!!.landed) field.land(keep = false) }
                    run.line != null -> field.hand(Angling.best(run.line!!))
                    run.shown != null -> if (run.shown == Signal.BITE && random.nextInt(8) > 0) field.hook() else field.wait(run.signal)
                    random.nextInt(4) == 0 -> open(Screen.WORLD)
                    else -> { field.bait((world.baits(hero).map { it.id } + CRUMBS).let { it[random.nextInt(it.size)] }); field.cast() }
                }
            }
            Screen.GATHERING -> {
                val walk = now.gathering!!.walk
                when {
                    walk.over -> open(Screen.WORLD)
                    walk.at == null -> field.approach(walk.offers[random.nextInt(walk.offers.size)])
                    walk.rightFirst != null -> field.tell(walk.rightFirst!! == (random.nextInt(5) > 0))
                    else -> { field.pick(all = world.harvest(hero, walk.at!!, now.now).first == 0); if (state.value.gathering!!.walk == walk) open(Screen.WORLD) }
                }
            }
            Screen.WORKSHOP -> {
                if (hero.work != null) return field.work(random.nextInt(3) == 0)
                now.bench.made?.let { made -> if (random.nextBoolean() || world.content.item(made).slot?.let { hero.worn[it]?.let(::own) != true } == true || better(hero, made)) wear(made) }
                val at = world.station(hero)
                val can = world.content.recipes.values.filter { it.at == at && world.knows(hero, it) }.flatMap { r -> r.choose.ifEmpty { listOf(null) }.map { r to it } }.filter { (r, m) -> world.enough(hero, r, m) }
                if (can.isEmpty() || random.nextInt(3) == 0) open(Screen.WORLD) else {
                    // Something for a place where there is nothing good yet comes first.
                    val better = can.filter { (r, _) -> world.content.item(r.makes).slot?.let { hero.worn[it]?.let(::own) != true } == true }
                        .ifEmpty { can.filter { (r, _) -> world.content.item(r.makes).slot != null && better(hero.copy(bag = hero.bag + (r.makes to 1)), r.makes) } }
                    better.ifEmpty { can }.let { it[random.nextInt(it.size)] }.let { (r, m) -> field.lay(r.id, m) }
                }
            }
            Screen.DIGGING -> {
                val run = now.digging
                val s = run?.shaft
                when {
                    s == null -> world.content.place(hero.place).veins.filter { hero.skill(Skill.MINING) >= it.skill && world.rested(hero, it.id, now.now) }.let { if (it.isEmpty() || world.pick(hero) == null) back() else field.openDig(it[random.nextInt(it.size)].id) }
                    s.over -> if (random.nextBoolean()) back() else field.openVeins()
                    s.firm > s.worst -> field.stroke(if (random.nextInt(5) == 0) Stroke.TAP else Stroke.SWING)
                    random.nextInt(4) == 0 -> back()
                    else -> field.climb()
                }
            }
            Screen.TRACKING -> {
                val run = now.hunt!!
                when {
                    run.stalk == null -> field.sign(random.nextInt(4) > 0 == run.trail.freshFirst)
                    run.stalk!!.over -> open(Screen.WORLD)
                    run.stalk!!.near && random.nextInt(3) == 0 -> field.move(Move.LOOK)
                    else -> field.move(Tracking.best(run.stalk!!))
                }
            }
            Screen.KITCHEN -> {
                val run = now.kitchen
                val can = world.content.dishes.values.flatMap { d -> d.choose.map { d to it } }.filter { (d, m) -> world.enough(hero, d, m) }
                when {
                    run.made != null -> { eat(run.made!!); open(Screen.WORLD) }
                    run.pot != null -> field.fire(Cooking.best(run.pot!!))
                    can.isEmpty() || random.nextInt(4) == 0 -> open(Screen.WORLD)
                    else -> can[random.nextInt(can.size)].let { (d, m) -> field.put(d.id, m) }
                }
            }
            Screen.KETTLE -> {
                val run = now.kettle
                when {
                    run.made != null -> { drink(run.made!!); open(Screen.WORLD) }
                    run.brew != null -> if (random.nextInt(12) == 0 && hero.brew?.told == false) field.readScroll() else field.ladle(if (random.nextInt(6) == 0) Ladle.entries[random.nextInt(5)] else run.brew!!.right(run.brew!!.now!!))
                    // What a task asks for goes first.
                    else -> world.brews().filter { world.enough(hero, it, null) }.sortedByDescending { world.content.item(it.makes).kind != Kind.DRAUGHT }.firstOrNull()?.takeIf { random.nextInt(4) > 0 }?.let { field.steep(it.id) } ?: open(Screen.WORLD)
                }
            }
            Screen.ORDERS -> { world.orders(now.now).forEach { field.deliver(it.id) }; open(Screen.WORLD) }
            Screen.DELVE -> below(random)
            Screen.HOUSE -> {
                home.harvest()
                world.plans(hero).filter { world.canAdd(hero, it) }.randomOrNull(random.kotlin())?.let { home.add(it.id) }
                world.beds(state.value.hero!!).forEachIndexed { i, bed -> if (bed == null) state.value.hero!!.bag.keys.firstOrNull { it in world.content.crops }?.let { home.plant(i, it) } }
                state.value.hero!!.bag.keys.firstOrNull { world.content.item(it).kind == Kind.KEEPSAKE }?.let { home.show(it) }
                home.bathe()
                open(Screen.WORLD)
            }
            Screen.MUSEUM -> { world.offers(hero).forEach { home.donate(it) }; open(Screen.WORLD) }
            Screen.PETS -> {
                hero.pets.keys.randomOrNull(random.kotlin())?.let { id ->
                    world.treats(hero, world.content.pets.getValue(id)).firstOrNull()?.let { home.feed(id, it) }
                    if (hero.coins > 400) home.train(id)
                    world.open(state.value.hero!!, id).firstOrNull()?.let { home.teach(id, it, world.content.pets.getValue(id).learns[Raising.CHOICES.indexOf(it)].random(random.kotlin()).id) }
                    home.lead(id)
                }
                back()
            }
            Screen.TAMING -> {
                val run = now.taming!!
                val pet = world.content.pets.getValue(run.pet)
                when {
                    run.taming == null -> world.treats(hero, pet).firstOrNull().let { if (it == null || !world.awaits(hero, pet, now.now) || hero.pets.size >= world.stalls(hero)) open(Screen.WORLD) else home.lure(it) }
                    run.taming!!.over -> open(Screen.WORLD)
                    else -> home.patience(if (random.nextInt(8) == 0) Patience.entries.random(random.kotlin()) else run.taming!!.mood!!.right)
                }
            }
            else -> {
                val run = now.haul ?: return
                if (run.haul.over) return leaveFight()
                if (run.table?.members?.any { it.seat != run.seat && it.idleSeconds > 25 } == true) return leaveFight()
                if (run.holds && run.table?.myMove == null) haul(Angling.best(run.haul.line))
            }
        }
    }

    private val outdoors = setOf(Screen.FISHING, Screen.GATHERING, Screen.WORKSHOP, Screen.HAUL, Screen.DIGGING, Screen.TRACKING, Screen.KITCHEN, Screen.KETTLE, Screen.ORDERS, Screen.DELVE, Screen.HOUSE, Screen.MUSEUM, Screen.PETS, Screen.TAMING)

    /** Goes where the story needs somebody and does what it asks for, with taps only. */
    private fun Controller.follow(random: Random, expert: Boolean = false) {
        val now = state.value
        val hero = now.hero ?: return
        if (now.screen == Screen.LOBBY) {
            // Both can wait at different places. Then one of them gives in.
            if (now.friend.letter?.callsTo != null && random.nextInt(20) == 0) answerCall() else if (random.nextInt(60) == 0) cancelWaiting()
            return
        }
        if (now.screen == Screen.FIGHT) return
        if (now.screen == Screen.PUZZLE) return solve(random)
        if (now.screen in outdoors) return outside(random)
        if (now.screen == Screen.LESSON || now.screen == Screen.RESULT || now.screen == Screen.LEARN) return study(random, expert)
        world.waiting(hero, now.friend.gifts).firstOrNull()?.let { unwrap(it) }
        now.talk?.let { t ->
            val replies = world.view(hero, t, now.now).replies
            return answer(replies[random.nextInt(replies.size)].index)
        }
        if (now.screen == Screen.SHOP) return if ("remedy" in world.content.beings.getValue(now.shop!!).sells && hero.count("remedy") < 4 && hero.coins >= 40) buy("remedy") else {
            val stall = world.content.beings.getValue(now.shop!!)
            // Whoever tries everything also has to tidy up now and then.
            if (world.space(hero) < 40) hero.bag.keys.filter { world.content.item(it).let { i -> i.quality != null && i.kind == Kind.EQUIPMENT || i.kind == Kind.FISH } }.take(12).forEach { id -> repeat(hero.count(id)) { sell(id) } }
            // Buy in one place, sell in another.
            hero.bag.keys.filter { world.content.item(it).kind == Kind.GOODS && it !in stall.sells }.forEach { sell(it) }
            stall.sells.firstOrNull { world.content.item(it).kind == Kind.GOODS && hero.count(it) == 0 && hero.coins > 120 }?.let { buy(it) }
            open(Screen.WORLD)
        }
        if ("hollow" !in hero.known && hero.doneSteps.containsAll(world.content.steps.keys - "oak.open" - "web.spider" - "web.mina")) {
            // Umi told where the last secret is, and at what hour.
            return if (hero.place != "trail") travel("trail") else if (now.now.part == io.github.abecedapo.tabiji.world.DayPart.NIGHT) { if (world.canGather(hero)) field.openGathering() else search() } else Unit
        }
        world.decision(hero)?.let { step ->
            val theirs = now.friend.letter?.votes?.firstOrNull { it.step == step.id }?.option
            val mine = theirs ?: step.choice!!.options.first().id
            if (hero.votes[step.id]?.option != mine) return decide(step.id, mine)
        }
        // Whoever stands in front of the way that a task asks for goes in.
        world.runs(hero).firstOrNull()?.let(world.content::cave)?.let { d -> listOf(d.gallery to d.short, d.deep to d.long).firstOrNull { it.first !in hero.doneSteps } }?.second?.let { way ->
            if (ready(hero) && random.nextInt(4) == 0) return if (hero.friend != null && now.friendAwake) delveTogether(way) else delveAlone(way)
        }
        when (random.nextInt(26)) {
            24 -> if (world.canBrew(hero)) field.openKettle()
            25 -> hero.bag.keys.filter { world.content.item(it).kind in setOf(Kind.MEAL, Kind.DRAUGHT) }.randomOrNull(random.kotlin())?.let { if (world.content.item(it).kind == Kind.MEAL) eat(it) else drink(it) }
            22 -> if (world.atHome(hero)) open(Screen.HOUSE) else if (world.offers(hero).isNotEmpty()) open(Screen.MUSEUM) else if (hero.pets.isNotEmpty()) open(Screen.PETS)
            23 -> if (world.shy(hero, now.now) != null) home.approach()
            12 -> if (world.canCook(hero)) field.openKitchen()
            13 -> if (world.canDig(hero)) field.openVeins()
            14 -> if (world.canTrack(hero)) field.openHunt()
            15 -> world.runs(hero).takeIf { it.isNotEmpty() }?.let { runs -> runs[random.nextInt(runs.size)].let { if (hero.friend != null && now.friendAwake) delveTogether(it) else delveAlone(it) } }
            16 -> if (world.canOrder(hero) && hero.place == "market") open(Screen.ORDERS)
            7 -> if (world.canFish(hero)) field.openFishing()
            8 -> if (world.canGather(hero) && world.growing(hero, now.now).isNotEmpty()) field.openGathering()
            9 -> if (world.canBuild(hero)) field.openBench()
            // Whoever has something better puts it on.
            4 -> hero.bag.keys.filter { world.content.item(it).kind == Kind.EQUIPMENT }.firstOrNull { better(hero, it) }?.let { wear(it) }
            10 -> hero.bag.keys.firstOrNull { world.content.item(it).parts.isNotEmpty() }?.let { field.clean(it) }
            11 -> world.master(hero)?.let { if (hero.friend != null && now.friendAwake) haulTogether() else haulAlone() }
            5 -> if (world.quests(hero).any { it.current?.learned != null }) open(Screen.LEARN)
            6 -> world.puzzle(hero)?.let { p -> if (hero.friend != null && now.friendAwake) solveTogether() else if (canRead(p)) solveAlone() }
            0 -> search()
            1 -> world.beings(hero, now.now).let { if (it.isNotEmpty()) approach(it[random.nextInt(it.size)].id) }
            2 -> if (world.foe(hero) != null) { if (hero.friend != null && now.friendAwake) fightTogether() else fightAlone() } else if (now.friend.letter?.callsTo != null) answerCall()
            3 -> if (hero.friend != null && hero.count("berries") > 5) give("berries", 1, "for you")
            else -> {
                // Kiku says where oak and resin come from.
                val open = world.quests(hero).mapNotNull { it.current }
                val wood = if (open.any { it.id == "wheel.wood" } && (hero.count("resin") < 2 || hero.count("branch.oak") < 4)) listOf("trail", "island", "trail", "island")
                    // The list at the forge says what is missing, and the hill has most of it.
                    else if (open.any { it.id == "hill.forge" } && world.content.recipes.values.none { r -> r.at == Station.FORGE && r.choose.any { world.enough(hero, r, it) } }) listOf("minehead", "minehead", "pond", "slope")
                    // Whoever falls in the mine is told what helps, and the first thing is better gear.
                    else if (open.any { it.id == "hill.deep" } && !ready(hero)) List(6) { "forge" }
                    else if (open.any { it.id in setOf("lantern.octopus", "lantern.throne", "fire.oni", "fire.dragon") } && world.loadout(hero).let { it.attack < 44 || it.defense < 62 } && random.nextInt(3) > 0) listOf("forge", "forge", "minehead", "slope")
                    // Setsu's street has fish for Tama, and Tama comes in the evening.
                    else if (open.any { it.id == "paws.tame" }) listOf("street", "street", "riverbank")
                    else if (open.any { it.id == "ride.wheel" }) (if (hero.count("resin") < 2 || hero.count("branch.oak") < 4) listOf("trail", "island") else listOf("valley", "market"))
                    else if (open.any { it.id == "trade.sell" }) listOf("market", "valley")
                    else open.flatMap { told[it.id].orEmpty() }
                val goal = (open.mapNotNull { it.place } + wood).filter { it in world.reachable(hero) }
                val paths = world.paths(hero).filter { it.open }.map { it.place.id }
                // The hidden place is no task before it is found.
                if ("ride" !in hero.started && random.nextInt(6) == 0 && "valley" in world.reachable(hero)) return travel("valley")
                if ("gift" !in hero.started && "boar.elder" in hero.doneSteps && random.nextInt(6) == 0 && "market" in world.reachable(hero)) return travel("market")
                if (world.quests(hero).all { it.finished }) return travel((world.reachable(hero) + hero.place).random(kotlin.random.Random(random.nextLong())))
                val to = if (goal.isNotEmpty() && random.nextInt(3) > 0) goal[random.nextInt(goal.size)] else paths[random.nextInt(paths.size)]
                travel(to)
            }
        }
    }

    @Test
    fun `two players finish the whole chapter together on a bad connection`() {
        val together = (0 until 4).sumOf { chapter(it * 100L) }
        assertTrue("they never fought together", together > 5)
        assertTrue("they never read together", sharedPuzzles > 3)
        assertTrue("they never went into the mine together", sharedMines > 3)
    }

    private var sharedPuzzles = 0
    private var sharedMines = 0

    private fun chapter(seed: Long): Int {
        var together = 0
        var puzzles = 0
        runTest(timeout = 4.minutes) {
        val server = InMemoryServer()
        val lines = List(2) { FlakyTransport(server, Random(seed + it + 1), 12) }
        val pair = pair(server)
        val (a, b) = pair
        // The bad connection begins once they have met.
        val random = Random(seed + 5)
        val phones = listOf(phone(copy(a), lines[0], seed), phone(copy(b), lines[1], seed + 9))
        pair.forEach { it.setVisible(false) }
        val story = world.content.story.flatMap { q -> q.steps.map { it.id } }
        var steps = 0
        while (phones.any { !it.hero.doneSteps.containsAll(story) } && steps++ < 160_000) {
            phones.forEachIndexed { i, p ->
                if (p.now.puzzle?.let { it.table != null && it.state.over } == true && p.now.screen == Screen.PUZZLE) puzzles++
                if (p.now.delve?.let { it.table != null && it.state.over } == true) sharedMines++
                // One of them knows kana already, the other one starts from nothing.
                p.follow(random, expert = i == 0)
                if (p.now.screen == Screen.FIGHT) {
                    p.playTurn()
                    val over = p.now.practice?.state?.over ?: p.now.coop?.fight?.over
                    if (over == true) {
                        if (p.now.coop != null) together++
                        p.leaveFight()
                    }
                }
            }
            wait(1000, server)
        }
        phones.forEach { assertTrue("everyone learned for themselves", it.hero.learned.containsAll(listOf("hiragana", "katakana", "being", "particles", "verbs", "polite", "joining", "doing", "conditions", "wishes", "giving").map { c -> "chapter.$c" })) }
        phones.forEach { assertTrue("after $steps votes ${phones.map { p -> "coop ${p.now.coop?.let { "${it.info.foe} seat ${it.info.seat} playing ${it.playing} over ${it.over} round ${it.round} my ${it.myMove} waits ${it.waitingFor} ${it.trouble} auto ${it.autoGuardIn} ${it.fight.intent} ${it.fight.fighters.map { f -> f.hp }} ${it.fight.enemy}" }} busy ${p.now.busy} ${p.hero.votes} ${p.hero.place} ${p.now.screen} ${p.now.friend.connected} ${p.now.conflict} ${p.hero.choices} ${world.quests(p.hero).mapNotNull { q -> q.current?.id }}" }} stuck at ${it.now.screen} ${it.now.talk} ${it.now.busy} ${it.now.problem} ${it.now.puzzle?.state} ${it.now.puzzle?.table?.trouble} ${it.now.puzzle?.table?.playing} ${it.hero.place}: ${world.quests(it.hero).mapNotNull { q -> q.current?.id }}", it.hero.doneSteps.containsAll(story)) }
        assertEquals(phones[0].hero.choices, phones[1].hero.choices)
        println("story finished after ${steps / 60} minutes, $together endings of shared fights, $puzzles of shared puzzles, $sharedMines of shared mines so far")
        }
        sharedPuzzles += puzzles
        return together
    }

    @Test
    fun `one player alone finishes everything without a server`() {
        repeat(4) { n ->
            runTest {
                val random = Random(n.toLong())
                val a = phone(FakeMemory("Ana"), null, n * 7L)
                a.begin("Ana", Style.entries[n])
                val all = world.content.steps.keys
                var steps = 0
                while (!a.hero.doneSteps.containsAll(all) && steps++ < 160_000) {
                    a.follow(random, expert = n == 0)
                    if (a.now.screen == Screen.FIGHT) { a.playTurn(); if (a.now.practice?.state?.over == true) a.leaveFight() }
                    wait(3000)
                }
                assertTrue("missing ${all - a.hero.doneSteps} level ${a.hero.level} bag ${a.hero.bag} worn ${a.hero.worn.values} beasts ${a.hero.beasts} foes ${a.hero.foes} depth ${a.hero.depth} ${a.hero.known} space ${world.space(a.hero)} ${a.hero.days} ${a.now.now.part} stuck at ${a.now.screen} ${a.now.talk} ${a.now.study.running?.let { "${it.kind} ${it.page} ${it.verdict} ${it.pages.size}" }} ${a.now.puzzle?.state} ${a.hero.place}: ${world.quests(a.hero).mapNotNull { q -> q.current?.id }}", a.hero.doneSteps.containsAll(all))
                assertEquals(null, a.hero.friend)
                assertEquals(1, a.hero.count("spectacles") + a.hero.worn.values.count { it == "spectacles" })
                println("alone: everything finished after ${steps / 20} minutes at level ${a.hero.level}")
            }
        }
    }

    @Test
    fun `two readers at different levels solve a puzzle and both are paid`() = runTest {
        val server = InMemoryServer()
        val pair = pair(server)
        pair.forEachIndexed { i, p ->
            val lessons = p.desk.teacher.lessons
            val known = if (i == 0) lessons.lessons.map { it.id }.toSet() else setOf("h1")
            val memory = copy(p)
            val steps = world.content.quests.getValue("letters").steps.takeWhile { it.id != "letters.reeds" }.map { io.github.abecedapo.tabiji.world.Done(it.id, sent = true) }
            memory.write(Memory.STUDY, Study.write(Study(lessons = known, shares = i == 0)))
            memory.write(Memory.HERO, io.github.abecedapo.tabiji.world.Saves.write(p.hero.copy(place = "lake", known = p.hero.known + "lake", done = p.hero.done.map { it.copy(sent = true) } + io.github.abecedapo.tabiji.world.Done("start.letters", sent = true) + steps)))
            p.setVisible(false)
        }
        val (a, b) = pair.map { phone(copy(it), server, 11) }
        wait(9000, server)
        assertTrue("shared", a.now.friend.letter!!.friend.lessons.isEmpty() && b.now.friend.letter!!.friend.lessons.size == a.desk.teacher.lessons.lessons.size)
        a.solveTogether(); wait(5000, server)
        assertEquals(Screen.LOBBY, a.now.screen)
        assertEquals("reeds", b.now.friend.letter!!.callsTo)
        b.answerCall(); wait(3000, server)
        val read = mutableSetOf<Int>()
        val random = Random(3)
        repeat(60) {
            listOf(a, b).forEach { p -> p.now.puzzle?.takeIf { !it.state.over }?.let { run ->
                assertTrue(run.reads != run.guides)
                if (run.reads) {
                    read += run.seat
                    if (run.seat == 1) assertTrue("a beginner reads only the first lesson", run.state.junction.signs.all { p.desk.teacher.canRead(p.now.study, it) })
                    p.solve(random)
                }
            } }
            wait(1100, server)
        }
        assertEquals(setOf(0, 1), read)
        assertEquals(a.now.puzzle!!.state.checksum(), b.now.puzzle!!.state.checksum())
        listOf(a, b).forEach { p ->
            assertTrue(p.now.spoils.isNotEmpty() && "letters.reeds" in p.hero.doneSteps)
            assertTrue("reading counts as a study day", p.now.study.days.isNotEmpty())
            p.leaveFight()
        }
        // The friend goes away, and everything still works alone.
        b.setVisible(false); wait(60_000, server)
        assertFalse(a.now.friendAwake)
        a.solveAlone()
        assertEquals(Screen.PUZZLE, a.now.screen)
        repeat(20) { a.solve(random) }
        assertEquals(Screen.WORLD, a.now.screen)
    }

    @Test
    fun `an explanation from the friend becomes a note, and helps both`() = runTest {
        val server = InMemoryServer()
        val (a, b) = pair(server)
        a.desk.startLesson("h1", skip = true)
        repeat(80) { a.study(Random(1), expert = false, taps = 1); if (a.now.screen == Screen.RESULT) return@repeat }
        a.askFriend("あ"); wait(10_000, server)
        val question = b.now.friend.letter!!.helps.single()
        assertEquals("あ", question.card)
        b.explain(question, "It looks like an apple"); wait(10_000, server)
        assertEquals("It looks like an apple", a.now.study.notes.getValue("あ").text)
        assertEquals("Bor", a.now.study.notes.getValue("あ").by)
        a.desk.write("あ", "my own words"); wait(10_000, server)
        assertEquals("an old explanation does not come back", "my own words", a.now.study.notes.getValue("あ").text)
        val (before, helper) = a.hero.xp to b.hero.xp
        a.desk.train(listOf("あ"))
        while (a.now.study.running != null) { val q = (a.now.study.running!!.page as? Page.Asked)?.question; if (q != null && a.now.study.running!!.verdict == null) a.desk.answer(q.right) else a.desk.next() }
        assertEquals(World.HELP_XP, a.hero.xp - before)
        wait(20_000, server)
        assertEquals("the one who explained gets the same", World.HELP_XP, b.hero.xp - helper)
        assertTrue(b.now.friend.letter!!.helps.single().solved)
        wait(20_000, server)
        assertEquals("and only once", World.HELP_XP, b.hero.xp - helper)
    }

    @Test
    fun `the timer runs for both, or for one alone`() = runTest {
        val server = InMemoryServer()
        val (a, b) = pair(server)
        a.startTimer(15); wait(10_000, server)
        assertTrue(b.now.timer!!.shared && b.now.timer!!.minutes == 15)
        b.desk.startLesson("h1", skip = true)
        repeat(6) { b.study(Random(1), expert = false, taps = 2) }
        val xp = a.hero.xp to b.hero.xp
        repeat(95) { wait(10_000, server) }
        assertNull(a.now.timer); assertNull(b.now.timer)
        assertEquals("nothing was learned, nothing is earned", xp.first, a.hero.xp)
        assertEquals(World.TIMER_XP, b.hero.xp - xp.second)
        a.startTimer(25); wait(10_000, server)
        b.stopTimer(); wait(10_000, server)
        assertNull("stopped for both", a.now.timer)

        val alone = phone(FakeMemory("Cene"), null)
        alone.begin("Cene"); alone.startTimer(15)
        assertFalse(alone.now.timer!!.shared)
        wait(15 * 60_000L + 25_000)
        assertNull(alone.now.timer)
    }

    @Test
    fun `lessons wait where they were left, and knowledge outlives a character`() = runTest {
        val memory = FakeMemory("Ana")
        val a = phone(memory, null)
        a.begin("Ana")
        a.desk.startLesson("h1")
        repeat(5) { a.study(Random(1), expert = false, taps = 1) }
        a.back()
        assertEquals(Screen.LEARN, a.now.screen)
        val again = phone(memory, null)
        assertEquals(a.now.study, again.now.study)
        again.desk.goOn()
        assertEquals(Screen.LESSON, again.now.screen)
        while (again.now.screen == Screen.LESSON) again.study(Random(2), expert = false, taps = 1)
        assertTrue("lesson.h1" in again.hero.learned)
        val xp = again.hero.xp
        assertTrue(xp >= World.LESSON_XP)
        again.startAgain()
        again.begin("Bine")
        assertTrue("lesson.h1" in again.hero.learned)
        assertEquals("but it pays only once", 0, again.hero.xp)
        assertTrue(again.desk.teacher.canRead(again.now.study, "いえ"))
    }

    @Test
    fun `what two devices learned apart comes together without a question`() = runTest {
        val server = InMemoryServer()
        val line = FlakyTransport(server, Random(1), 0)
        val phone = phone(FakeMemory("Ana"), line)
        phone.begin("Ana"); wait(40_000, server)
        phone.inviteDevice(); wait(100)
        val computer = phone(FakeMemory(""), server)
        computer.claim(phone.now.deviceCode!!); wait(1000)
        fun Controller.lesson(id: String) { desk.startLesson(id, skip = true); while (now.screen == Screen.LESSON) study(Random(2), expert = false, taps = 1); open(Screen.WORLD) }
        phone.lesson("h1"); phone.setVisible(false); wait(60_000, server)
        computer.setVisible(false); computer.setVisible(true); wait(60_000, server)
        assertEquals("the save arrives", setOf("h1"), computer.now.study.lessons)
        line.offline = true
        computer.lesson("h2"); computer.setVisible(false); wait(60_000, server)
        assertEquals(setOf("h1", "h2"), Study.read(server.getStudy(copy(phone).identity!!, 0)!!.data!!)!!.lessons)
        phone.desk.typing(true)
        line.offline = false; phone.setVisible(true); wait(60_000, server)
        assertEquals(setOf("h1", "h2"), phone.now.study.lessons)
        assertTrue(phone.now.study.typing)
        assertNull("nobody was asked", phone.now.conflict)
        assertTrue("lesson.h2" in phone.hero.learned)
        wait(60_000, server)
        assertTrue(Study.read(server.getStudy(copy(phone).identity!!, 0)!!.data!!)!!.typing)
    }

    @Test
    fun `words of the world come back in the reviews`() = runTest {
        val a = phone(FakeMemory("Ana"), null)
        a.begin("Ana")
        a.approach("haru"); a.answer(0)
        assertTrue("はじめまして" in a.now.study.words)
        assertEquals(0, a.desk.teacher.due(a.now.study, a.now.day).size)
        assertEquals(1, a.desk.teacher.due(a.now.study, a.now.day + 1).size)
    }

    @Test
    fun `two friends walk through the old mine and both are paid once`() = runTest {
        val server = InMemoryServer()
        val old = pair(server)
        old.forEach { it.setVisible(false) }
        val (a, b) = old.mapIndexed { i, p -> veteran(if (i == 0) "Ana" else "Bor", if (i == 0) "minehead" else "square", server, 20L + i, copy(p), p.hero.friend) }
        wait(9000, server)
        a.delveTogether("deep"); wait(9000, server)
        assertEquals(Screen.LOBBY, a.now.screen)
        assertEquals("deep", b.now.friend.letter!!.callsTo)
        b.answerCall(); wait(3000, server)
        assertEquals(Screen.DELVE, a.now.screen)
        assertEquals("whoever answers walks there", "minehead", b.hero.place)
        through(listOf(a, b), server)
        val state = a.now.delve!!.state
        assertTrue(state.over)
        assertEquals(state.checksum(), b.now.delve!!.state.checksum())
        assertEquals(Trouble.NONE, a.now.delve!!.table!!.trouble)
        listOf(a, b).forEach { p ->
            assertTrue(p.now.spoils.isNotEmpty())
            assertEquals("the meal is gone", null, p.hero.meal)
            assertTrue("the book knows who was met", p.hero.foes.keys.any { it in setOf("bats", "crab", "wisp") } && p.now.delve!!.fought.keys.all { it in p.hero.foes })
            val hero = p.hero
            p.leaveFight(); wait(5000, server)
            assertEquals(hero.bag, p.hero.bag)
            assertFalse(p.now.canContinue)
        }
    }

    @Test
    fun `the way back asks first, and whoever turns back keeps the find`() = runTest {
        val a = veteran("Ana", "minehead", null, 3)
        assertTrue("deep" in world.runs(a.hero))
        a.delveAlone("deep")
        val random = Random(2)
        while (a.now.delve!!.state.let { !it.over && (it.fight != null || it.loot.size < 3) }) a.below(random)
        val found = a.now.delve!!.state.loot.size
        assertTrue(found >= 3)
        val before = a.hero
        a.back()
        assertEquals(Screen.DELVE, a.now.screen)
        assertTrue(a.now.delve!!.leaving)
        a.back()
        assertFalse("the back button on that page means stay", a.now.delve!!.leaving)
        assertEquals(before, a.hero)
        a.leaveDelve(); a.leaveDelve()
        assertEquals(Screen.WORLD, a.now.screen)
        assertTrue(a.hero.xp > before.xp && a.hero.bag != before.bag)
        assertTrue("the find is told", a.now.news.isNotEmpty())
        assertNull(a.now.delve)
    }

    @Test
    fun `answers decide a fight, and what was wrong comes back`() = runTest {
        val a = veteran("Ana", "clearing", null, 5)
        a.fightAlone()
        val start = a.now.practice!!.state
        val first = a.now.asking!!
        assertTrue("it begins with a question and without a clock", first.strikes && first.challenge.seconds == null)
        val xp = a.hero.xp
        a.answer(first.question.right)
        assertEquals(Fight.resolve(start, mapOf(0 to Deed.HIT)).state, a.now.practice!!.state)
        assertTrue(a.now.told!!.verdict.good && !a.now.told!!.waits && a.hero.xp > xp)
        // Its turn: there is a clock, and too late means that the blow lands.
        val before = a.now.practice!!.state
        assertTrue(!a.now.asking!!.strikes && a.now.asking!!.challenge.seconds!! > 0)
        a.answer(null)
        assertEquals(Fight.resolve(before, mapOf(0 to Deed.OPEN)).state, a.now.practice!!.state)
        assertTrue("nothing goes on until the mistake was read", a.now.told!!.waits && a.now.asking == null)
        a.goOn()
        val wrong = a.now.asking!!
        a.answer("x")
        assertTrue(a.now.told!!.waits && a.now.told!!.deed == Deed.MISS)
        val again = generateSequence { a.goOn(); a.now.asking?.also { a.answer(it.question.right) } }.take(12).filter { it.question.card == wrong.question.card && it.question.prompt == wrong.question.prompt }
        assertTrue("it is asked again in the same fight", again.any() || a.now.fight!!.over)
    }

    @Test
    fun `a fight teaches somebody who knows nothing, and the final exam ends a chapter`() = runTest {
        val memory = FakeMemory("Ana")
        val a = phone(memory, null)
        a.begin("Ana")
        a.practise()
        assertTrue("the first thing is a new sign", a.now.asking!!.teaches && a.now.asking!!.challenge.teach!!.card == "あ")
        a.understood()
        assertFalse(a.now.asking!!.teaches)
        var fights = 0
        while (a.now.study.lessons.isEmpty() && fights < 30) {
            if (a.now.fight?.over != false) { fights++; a.practise() }
            if (a.now.asking?.teaches == true) a.understood()
            a.now.asking?.let { a.answer(it.question.right) } ?: a.goOn()
        }
        assertTrue("$fights fights for the first lesson", fights in 2..5 && "h1" in a.now.study.lessons)
        assertTrue("the world knows about it", "lesson.h1" in a.hero.learned)
        // The whole chapter would take a while, so the rest of it is learned at once here.
        val study = a.desk.teacher.lessons.chapters[0].lessons.fold(a.now.study) { s, l -> s.copy(lessons = s.lessons + l.id, cards = s.cards + l.cards.associateWith { s.cards[it] ?: Fsrs.review(null, Grade.GOOD, a.now.day) }) }
        memory.write(Memory.STUDY, Study.write(study))
        teach(phone(memory, null))
    }

    private fun teach(a: Controller) {
        assertEquals("hiragana", a.waitingExam()!!.id)
        a.takeExam("hiragana")
        assertTrue("every question has a clock", a.now.asking!!.challenge.seconds != null && a.now.asking!!.strikes)
        while (!a.now.fight!!.over) { a.goOn(); a.now.asking?.let { a.answer("x") } }
        assertTrue("whoever knows nothing loses", a.now.practice!!.state.outcome == Outcome.LOST && !a.desk.teacher.passed(a.now.study, "hiragana"))
        assertTrue("it says what to look at", a.now.gained.size in 2..4)
        a.again()
        assertEquals("hiragana", a.now.exam)
        while (!a.now.fight!!.over) a.answer(a.now.asking!!.question.right)
        assertTrue(a.desk.teacher.passed(a.now.study, "hiragana") && "chapter.hiragana" in a.hero.learned && a.waitingExam() == null)
        assertEquals(Standing.MASTERED, a.desk.teacher.standing(a.now.study, "hiragana"))
    }

    @Test
    fun `somebody without a clock gets one only in an exam, and twice as long`() = runTest {
        val a = phone(FakeMemory("Ana"), null)
        a.begin("Ana")
        a.takeExam("hiragana")
        val usual = a.now.asking!!.challenge.seconds!!
        a.leaveFight()
        a.field.calm(true)
        repeat(3) {
            a.practise()
            while (!a.now.fight!!.over) { if (a.now.asking?.teaches == true) a.understood(); a.now.asking?.let { assertNull(it.challenge.seconds); a.answer(it.question.right) } ?: a.goOn() }
        }
        a.takeExam("hiragana")
        assertTrue("${a.now.asking!!.challenge.seconds} against $usual", a.now.asking!!.challenge.seconds!! >= 10)
    }

    @Test
    fun `the check before the journey skips what is known`() = runTest {
        val a = phone(FakeMemory("Ana"), null)
        a.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW, check = true)
        assertEquals(Screen.CHECK, a.now.screen)
        while (!a.now.check!!.done) a.now.check!!.let { c -> a.checked(if (c.at < 3) c.question.right else null) }
        assertEquals(3, a.now.check!!.low)
        assertTrue("${a.now.check!!.asked} questions", a.now.check!!.asked <= 30)
        a.closeCheck()
        assertEquals(Screen.WORLD, a.now.screen)
        assertTrue(a.hero.learned.containsAll(listOf("chapter.hiragana", "chapter.katakana", "chapter.being")))
        a.practise()
        val order = a.desk.teacher.lessons.chapters[3]
        repeat(12) { a.goOn(); a.now.asking?.let { q -> q.challenge.teach?.takeIf { it.lesson.isNotEmpty() }?.let { t -> assertEquals(order.id, a.desk.teacher.lessons.chapterOf(a.desk.teacher.lessons.lessonOf(t.card).id).id) }; if (q.teaches) a.understood(); a.answer(q.question.right) } }
        assertTrue(a.now.taught.isNotEmpty())
    }

    @Test
    fun `five small quests a day, each of them once`() = runTest {
        val memory = FakeMemory("Ana")
        val new = phone(memory, null)
        new.begin("Ana")
        new.desk.startDare(0, DareLevel.EASY)
        assertNull("nobody can do them without a few signs", new.now.dare)
        memory.write(Memory.STUDY, Study.write(new.desk.teacher.place(new.now.study, 2, new.now.day)))
        val a = phone(memory, null)
        val coins = a.hero.coins
        for (n in 0 until 5) {
            a.desk.startDare(n, DareLevel.HARD)
            while (!a.now.dare!!.over) { a.desk.hideRow(); a.desk.answerDare(a.now.dare!!.now.question.right) }
            assertFalse(a.now.dare!!.lost)
            a.desk.leaveDare()
        }
        assertEquals(coins + 5 * DareLevel.HARD.coins + 50, a.hero.coins)
        a.desk.startDare(0, DareLevel.EASY)
        assertNull("once a day", a.now.dare)
        wait(24 * 3_600_000L)
        a.desk.startDare(1, DareLevel.HARD)
        a.desk.hideRow(); a.desk.answerDare("x")
        assertTrue(a.now.dare!!.verdict != null && !a.now.dare!!.over)
        a.desk.nextDare()
        assertTrue("one mistake is too many here", a.now.dare!!.lost && a.now.dare!!.over)
        a.desk.leaveDare()
        assertEquals(false, a.world.dared(a.hero, 1, a.now.day))
    }

    @Test
    fun `the looks can be changed at any time, also with an own colour`() = runTest {
        val memory = FakeMemory("Ana")
        val a = phone(memory, null)
        a.begin("Ana")
        val new = Look(hair = "topknot", hairColour = "#3F8A5F", top = "robe", neck = "cape", band = "none", mark = "scar")
        a.open(Screen.RESTYLE); a.restyle(new)
        assertEquals(Screen.HERO, a.now.screen)
        assertEquals(new, phone(memory, null).now.hero!!.look)
    }

    @Test
    fun `nothing from a shaft or a pot is lost by leaving`() = runTest {
        val memory = FakeMemory("Ana")
        val a = veteran("Ana", "minehead", null, 9, memory)
        a.field.openVeins(); a.field.openDig("red")
        repeat(3) { a.field.stroke(Stroke.SWING) }
        val found = a.now.digging!!.shaft.found
        a.back()
        assertEquals(Screen.WORLD, a.now.screen)
        found.groupingBy { it }.eachCount().forEach { (id, n) -> assertEquals(n + (veteran("Ana", "minehead").bag[id] ?: 0), a.hero.count(id)) }

        a.travel("slope"); a.travel("clearing"); a.travel("trail"); a.travel("edge"); a.travel("square"); a.travel("inn")
        val dish = world.content.dishes.getValue("stew")
        a.field.openKitchen(); a.field.put("stew", dish.choose.first())
        a.field.fire(Fire.MORE)
        val pot = a.now.kitchen.pot!!
        val b = phone(memory, null)
        b.field.openKitchen()
        assertEquals("the pot waits on another day as well", pot, b.now.kitchen.pot)
        while (b.now.kitchen.made == null) b.field.fire(Cooking.best(b.now.kitchen.pot!!))
        val made = b.now.kitchen.made!!
        b.eat(made)
        assertEquals(made, b.hero.meal)
        wait(Moment.DAY + 120_000)
        assertNull("a meal does not last for ever", b.hero.meal)
    }

    @Test
    fun `friends fight side by side with their own strength and both are paid once`() = runTest {
        val server = InMemoryServer()
        val pair = pair(server)
        val (a, b) = pair
        listOf(a, b).forEach { p ->
            // Straight to the clearing, as if the first tasks were done.
            val memory = copy(p)
            val done = world.content.quests.getValue("boar").steps.take(4).map { io.github.abecedapo.tabiji.world.Done(it.id, sent = true) }
            memory.write(Memory.HERO, io.github.abecedapo.tabiji.world.Saves.write(p.hero.copy(place = if (p === a) "clearing" else "square", known = p.hero.known + "clearing", done = p.hero.done.map { it.copy(sent = true) } + done, bag = mapOf("remedy" to 5))))
        }
        pair.forEach { it.setVisible(false) }
        val (c, d) = listOf(phone(copy(a), server), phone(copy(b), server, 9))
        wait(9000, server)
        c.fightTogether(); wait(2000, server)
        assertEquals(Screen.LOBBY, c.now.screen)
        wait(9000, server)
        assertEquals("boar", d.now.friend.letter!!.callsTo)
        d.answerCall(); wait(3000, server)
        assertEquals(Screen.FIGHT, c.now.screen)
        assertEquals(Screen.FIGHT, d.now.screen)
        assertEquals("clearing", d.hero.place)
        assertEquals("each brings their own strength", world.loadout(d.hero).critical, c.now.coop!!.fight.fighters[1].loadout.critical)
        listOf(c, d).fight(this)
        assertEquals(c.now.coop!!.fight.checksum(), d.now.coop!!.fight.checksum())
        assertEquals(Trouble.NONE, c.now.coop!!.trouble)
        listOf(c, d).forEach { p ->
            val me = p.now.coop!!.let { it.fight.fighters[it.info.seat] }
            assertEquals("used remedies are gone", 5 - (me.loadout.potions - me.potions), p.hero.count("remedy"))
            assertTrue(p.now.spoils.isNotEmpty())
            val xp = p.hero.xp
            p.leaveFight(); wait(5000, server)
            assertEquals(xp, p.hero.xp)
            assertEquals(Screen.WORLD, p.now.screen)
            assertFalse(p.now.canContinue)
        }
    }

    @Test
    fun `a shared fight survives a closed app`() = runTest {
        val server = InMemoryServer()
        val memory = FakeMemory("Ana")
        val a = phone(memory, server)
        val b = phone(FakeMemory("Bor"), server)
        a.invite(); wait(10)
        b.join(a.now.coop!!.info.code.lowercase()); wait(2500)
        assertEquals(Screen.FIGHT, a.now.screen)
        repeat(2) { a.playTurn(); b.playTurn(); wait(2500) }
        val before = a.now.coop!!.fight
        a.setVisible(false)

        val again = phone(memory, server)
        assertTrue(again.now.canContinue)
        again.resume(); wait(2500)
        assertEquals(before.checksum(), again.now.coop!!.fight.checksum())
        assertEquals(Screen.FIGHT, again.now.screen)
        listOf(again, b).fight(this)
        assertTrue(again.now.coop!!.fight.over)
        assertTrue("practice pays nothing", again.now.spoils.isEmpty())
    }

    @Test
    fun `gifts travel even when the giver goes offline first`() = runTest {
        val server = InMemoryServer()
        val line = FlakyTransport(server, Random(1), 0)
        val (a, b) = pair(server, one = line)
        line.offline = true
        a.give("remedy", 2, "for the boar")
        assertEquals(0, a.hero.count("remedy"))
        wait(9000, server)
        assertEquals(1, a.hero.outbox.size)
        assertFalse(a.now.friend.connected)
        line.offline = false
        wait(20_000, server)
        assertTrue(a.hero.outbox.isEmpty())
        val gift = world.waiting(b.hero, b.now.friend.gifts).single()
        b.unwrap(gift); b.unwrap(gift)
        assertEquals(4, b.hero.count("remedy"))
        wait(12_000, server)
        assertTrue("the giver sees that it was opened", a.now.friend.gifts.single().taken)
        b.leaveFriend(); wait(12_000, server)
        assertNull(a.hero.friend)
        assertNull(b.hero.friend)
    }

    @Test
    fun `a character moves to a second device and back`() = runTest {
        val server = InMemoryServer()
        val phone = phone(FakeMemory("Ana"), server)
        phone.begin("Ana"); wait(30_000, server)
        phone.inviteDevice(); wait(100)
        val computer = phone(FakeMemory(""), server)
        computer.claim(phone.now.deviceCode!!); wait(1000)
        assertEquals(phone.hero, computer.hero)
        phone.setVisible(false)
        computer.approach("haru"); computer.answer(1); wait(1000)
        computer.search(); computer.answer(0); computer.answer(1); computer.answer(0)
        computer.setVisible(false); wait(1000)
        phone.setVisible(true); wait(1000)
        assertEquals("the phone continues where the computer stopped", computer.hero, phone.hero)
    }

    @Test
    fun `two devices that both played on ask which game to keep`() = runTest {
        val server = InMemoryServer()
        val line = FlakyTransport(server, Random(1), 0)
        val phone = phone(FakeMemory("Ana"), line)
        phone.begin("Ana"); wait(30_000, server)
        phone.inviteDevice(); wait(100)
        val computer = phone(FakeMemory(""), server)
        computer.claim(phone.now.deviceCode!!); wait(1000)
        line.offline = true
        phone.travel("market"); wait(5000, server)
        computer.travel("forge"); wait(40_000, server)
        line.offline = false
        wait(60_000, server)
        val conflict = phone.now.conflict
        assertNotNull(conflict)
        assertTrue("Forge" in conflict!!.there && "Market" in conflict.here)
        phone.solve(mine = false); wait(1000)
        assertEquals("forge", phone.hero.place)
        assertNull(phone.now.conflict)

        // The other way round: this device wins, and the server takes its save.
        line.offline = true
        phone.travel("square"); phone.travel("riverbank"); wait(5000, server)
        computer.travel("square"); wait(40_000, server)
        line.offline = false; wait(60_000, server)
        phone.solve(mine = true); wait(1000)
        assertEquals("riverbank", phone.hero.place)
        assertTrue("Riverbank" in server.getSave(copy(phone).identity!!, 0)!!.label)
    }

    @Test
    fun `restore points go back, but never past a gift`() = runTest {
        val server = InMemoryServer()
        val (a, _) = pair(server)
        a.savePoint(1)
        a.travel("market")
        assertTrue(a.canRestore(a.now.points[1]!!, a.hero))
        a.restore(1)
        assertEquals("square", a.hero.place)
        a.give("remedy", 1, "")
        assertFalse(a.canRestore(a.now.points[1]!!, a.hero))
        val before = a.hero
        a.restore(1)
        assertEquals(before, a.hero)
        assertEquals("points survive a restart", a.now.points, phone(copy(a), null).now.points)
    }

    @Test
    fun `everything is saved after each action and works without a server`() = runTest {
        val memory = FakeMemory("")
        val a = phone(memory, null)
        assertEquals(Screen.TITLE, a.now.screen)
        a.begin("Ana")
        a.approach("haru")
        repeat(4) { a.answer(1.coerceAtMost(world.view(a.hero, a.now.talk!!, a.now.now).replies.lastIndex)) }
        a.travel("forge")
        val again = phone(memory, null)
        assertEquals(a.hero, again.hero)
        assertEquals(Screen.WORLD, again.now.screen)
        assertFalse(again.now.online)
        a.startAgain()
        assertEquals(Screen.TITLE, a.now.screen)
        assertNull(phone(memory, null).now.hero)
    }

    @Test
    fun `running away costs only what was drunk`() = runTest {
        val a = phone(FakeMemory("Ana"), null)
        a.begin("Ana")
        val before = a.hero
        a.practise()
        assertFalse(a.now.counts)
        a.leaveFight()
        assertEquals(before, a.hero)
        assertEquals(Screen.WORLD, a.now.screen)
    }

    @Test
    fun `problems are explained and nothing hangs`() = runTest {
        val server = InMemoryServer()
        val a = phone(FakeMemory("Ana"), server)
        a.join("NOPE22"); wait(10)
        assertNotNull(a.now.problem)
        assertFalse(a.now.busy)
        a.open(Screen.TITLE)
        assertNull(a.now.problem)
        a.begin("Ana")
        a.inviteFriend(); wait(100)
        a.acceptFriend(a.now.friend.code!!); wait(100)
        assertTrue("own code" in a.now.problem!!)
    }

    @Test
    fun `explanations are there when somebody asks for them`() = runTest {
        val a = phone(FakeMemory("Ana"), null)
        a.practise()
        assertFalse(a.now.help)
        a.toggleHelp()
        assertTrue(a.now.help)
        a.back()
        assertTrue("the way back closes them and not the fight", !a.now.help && a.now.screen == Screen.FIGHT)
    }

    @Test
    fun `a full device stops nothing and loses nothing`() = runTest {
        val memory = FakeMemory("Marcel")
        val game = phone(memory, null)
        game.begin("Marcel")
        val stored = memory.texts.getValue(Memory.HERO)
        memory.full = true
        game.travel("forge")
        assertEquals("the game goes on", "forge", game.state.value.hero!!.place)
        assertTrue("the player hears about it", game.state.value.unsaved)
        assertEquals("the old save is still whole", stored, memory.texts[Memory.HERO])
        game.saveAgain()
        assertTrue(game.state.value.unsaved)
        memory.full = false
        game.setVisible(false)
        assertFalse("leaving the game tries again", game.state.value.unsaved)
        assertEquals("forge", Saves.read(memory.texts.getValue(Memory.HERO))!!.place)
        assertEquals("forge", phone(memory, null).state.value.hero!!.place)
    }

    @Test
    fun `a damaged file falls back to the version before it`() {
        val folder = Files.createTempDirectory("store").toFile()
        val store = FileStore(folder)
        assertNull(store.read("hero"))
        store.write("hero", "one"); store.write("hero", "two")
        assertEquals("two", FileStore(folder).read("hero"))
        assertEquals("one", store.older("hero"))
        File(folder, "hero.json").writeText("")
        assertEquals("one", store.read("hero"))
        store.write("hero", null)
        assertNull(store.read("hero"))
    }
}
