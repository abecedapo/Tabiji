package io.github.abecedapo.tabiji

import com.sun.net.httpserver.HttpServer
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.session.SupabaseTransport
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.session.myChoice
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Difficulty
import io.github.abecedapo.tabiji.world.Done
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Saves
import io.github.abecedapo.tabiji.world.Style
import io.github.abecedapo.tabiji.world.beds
import io.github.abecedapo.tabiji.world.rooms
import io.github.abecedapo.tabiji.world.World
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.Executors

/**
 * Two complete games talk to the real database functions over the real protocol.
 * tools/backend_test.sh starts such a server on this computer and sets the address. Otherwise this test is skipped.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BackendTest {
    private val world = World(Content.load())

    /** Supabase answers below /rest/v1, the plain server at its root. */
    private fun door(target: String): HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/rest/v1/") { exchange ->
            val out = URL(target + exchange.requestURI.path.removePrefix("/rest/v1")).openConnection() as HttpURLConnection
            out.requestMethod = "POST"
            out.doOutput = true
            out.setRequestProperty("Content-Type", exchange.requestHeaders.getFirst("Content-Type"))
            out.outputStream.use { exchange.requestBody.copyTo(it) }
            val body = (if (out.responseCode < 400) out.inputStream else out.errorStream)?.readBytes() ?: ByteArray(0)
            exchange.sendResponseHeaders(out.responseCode, if (body.isEmpty()) -1 else body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        start()
    }

    @Test
    fun `two games meet, share, give, fight and move over the real server functions`() = runBlocking {
        val target = System.getenv("TABIJI_TEST_SERVER").orEmpty()
        assumeTrue("no server", target.isNotEmpty())
        val door = door(target)
        val main = Dispatchers.Default.limitedParallelism(1)
        val scope = CoroutineScope(main)

        suspend fun game(name: String, ready: Boolean, style: Style = Style.BLADE): Controller = withContext(main) {
            val memory = FakeMemory(name)
            if (ready) {
                val hero = world.create(name, Look(), style, Difficulty.GENTLE, Reading.NEW).hero
                val done = world.content.quests.getValue("boar").steps.take(4).map { Done(it.id) } + Done("start.letters") +
                    world.content.quests.getValue("letters").steps.takeWhile { it.id != "letters.reeds" }.map { Done(it.id) } +
                    listOf("start.hunt", "hunt.gen", "start.master", "start.calls", "calls.gen", "calls.use", "start.hill").map { Done(it) } +
                    world.content.quests.getValue("hill").steps.takeWhile { it.id != "hill.gallery" }.map { Done(it.id) } +
                    listOf("start.empty", "start.ride", "ride.wheel", "start.paper", "paper.aya").map { Done(it) } + world.content.quests.getValue("empty").steps.takeWhile { it.id != "empty.questions" }.map { Done(it.id) }
                memory.write(Memory.HERO, Saves.write(hero.copy(place = "clearing", known = hero.known + listOf("edge", "trail", "clearing", "riverbank", "lake", "slope", "minehead", "square", "market", "valley", "street", "home", "museum"), coins = 500, learned = setOf("chapter.being", "chapter.particles"), unlocked = setOf("skill.word", "skill.shield", "mining"), xp = 3000, done = hero.done + done, bag = mapOf("remedy" to 6, "vest.scale_fine" to 1, "branch.oak" to 20, "fibre" to 20, "cucumber" to 3, "coal" to 1, "salt" to 1))))
                // One knows everything, the other one only the first lesson.
                val lessons = Lessons.load().lessons.map { it.id }.toSet()
                memory.write(Memory.STUDY, Study.write(Study(lessons = if (name == "Ana") lessons else setOf("h1"))))
            }
            Controller(memory, SupabaseTransport("http://127.0.0.1:${door.address.port}", "test"), scope, Dispatchers.IO.limitedParallelism(1), world) { System.nanoTime() }
        }
        suspend fun Controller.on(act: Controller.() -> Unit) = withContext(main) { act() }
        suspend fun Controller.until(what: String, fine: (GameState) -> Boolean) {
            try {
                withTimeout(30_000) { while (!fine(state.value)) delay(50) }
            } catch (e: Exception) {
                throw AssertionError("$what: ${state.value.let { "${it.screen} ${it.problem} ${it.friend}" }}", e)
            }
        }

        val a = game("Ana", ready = true)
        val b = game("Žan", ready = true, Style.BOW)
        a.on { inviteFriend() }
        a.until("a code") { it.friend.code != null }
        b.on { acceptFriend(a.state.value.friend.code!!.lowercase()) }
        a.until("Ana has a friend") { it.hero!!.friend?.name == "Žan" && it.friendHere }
        b.until("Žan has a friend") { it.hero!!.friend?.name == "Ana" && it.friendHere }

        a.on { give("remedy", 2, "za boj") }
        b.until("a gift arrives") { it.friend.gifts.any { g -> !g.mine && g.note == "za boj" } }
        b.on { unwrap(state.value.friend.gifts.first { !it.mine }) }
        assertEquals(8, b.state.value.hero!!.count("remedy"))
        a.until("Ana sees it opened") { it.friend.gifts.any { g -> g.mine && g.taken } }

        // Something from a workbench, with its quality.
        a.on { give("vest.scale_fine", 1, "") }
        b.until("the vest arrives") { it.friend.gifts.any { g -> !g.mine && g.item == "vest.scale_fine" } }
        b.on { unwrap(state.value.friend.gifts.first { it.item == "vest.scale_fine" }); wear("vest.scale_fine") }

        for (foe in listOf("boar", "wolf")) {
        if (foe == "wolf") a.on { travel("trail") }
        a.on { fightTogether() }
        b.until("Žan is called to the $foe") { it.friend.letter?.callsTo == foe }
        b.on { answerCall() }
        listOf(a, b).forEach { it.until("the fight begins") { s -> s.screen == Screen.FIGHT && s.coop?.fight?.breed?.id == foe } }
        withTimeout(90_000) {
            while (listOf(a, b).any { it.state.value.coop?.fight?.over != true }) {
                listOf(a, b).forEach { p ->
                    p.on {
                        val c = state.value.coop!!
                        val fight = c.fight
                        if (!fight.over && c.myChoice == null && fight.fighters[c.info.seat].standing) {
                            val i = fight.intent
                            choose(if (i is Intent.Heavy) Choice.entries.first { it.braces == i.direction } else if (i == Intent.Harden) Choice.BREAK else Fight.choicesFor(fight, c.info.seat).first())
                        }
                    }
                }
                delay(100)
            }
        }
        assertEquals(a.state.value.coop!!.fight.checksum(), b.state.value.coop!!.fight.checksum())
        assertTrue(a.state.value.spoils.isNotEmpty() && b.state.value.spoils.isNotEmpty())
        listOf(a, b).forEach { it.on { leaveFight() } }
        }

        // The big catch: one of them watches, the other one holds
        a.on { travel("lake"); haulTogether() }
        b.until("Žan is called to the water") { it.friend.letter?.callsTo == "nushi" }
        b.on { answerCall() }
        listOf(a, b).forEach { it.until("the line is in the water") { s -> s.screen == Screen.HAUL } }
        withTimeout(90_000) {
            while (listOf(a, b).any { it.state.value.haul?.haul?.over != true }) {
                listOf(a, b).forEach { p -> p.on { state.value.haul?.let { run -> if (run.holds && !run.haul.over && run.table?.myMove == null) haul(Angling.best(run.haul.line)) } } }
                delay(100)
            }
        }
        assertEquals(a.state.value.haul!!.haul.checksum(), b.state.value.haul!!.haul.checksum())
        listOf(a, b).forEach { p -> p.until("both are paid") { it.spoils.isNotEmpty() }; p.on { leaveFight() } }

        // The old mine: numbers in the chambers, skills in the fights, and all of it through the same function.
        a.on { listOf("riverbank", "square", "edge", "trail", "clearing", "slope", "minehead").forEach { travel(it) }; delveTogether("gallery") }
        b.until("Žan is called to the mine") { it.friend.letter?.callsTo == "gallery" }
        b.on { answerCall() }
        listOf(a, b).forEach { it.until("they are in the mine") { s -> s.screen == Screen.DELVE } }
        var spoken = 0
        withTimeout(120_000) {
            while (listOf(a, b).any { it.state.value.delve?.state?.over != true }) {
                listOf(a, b).forEach { p ->
                    p.on {
                        val run = state.value.delve ?: return@on
                        val s = run.state
                        val asking = state.value.asking
                        val fight = s.fight
                        when {
                            s.over || run.moved != null || run.seat !in s.seats -> Unit
                            asking != null -> { answerSkill(asking.question.right); spoken++ }
                            fight != null -> fight.intent.let { i -> val can = Fight.choicesFor(fight, run.seat); choose(if (i is Intent.Heavy) Choice.entries.first { it.braces == i.direction } else if (Choice.WORD in can) Choice.WORD else if (fight.faded || i == Intent.Harden || fight.enemy.defense > 60) Choice.BREAK else can.first()) }
                            else -> delve(if (s.lock != null) "${s.lock!!.right}" else "0")
                        }
                    }
                }
                delay(100)
            }
        }
        assertTrue("a skill went over the wire", spoken > 0)
        assertEquals(a.state.value.delve!!.state.checksum(), b.state.value.delve!!.state.checksum())
        listOf(a, b).forEach { p -> p.until("both are paid for the mine") { it.spoils.isNotEmpty() }; p.on { leaveFight() } }

        // A puzzle at two levels
        a.on { listOf("slope", "clearing", "trail", "edge", "square", "riverbank", "lake").forEach { travel(it) }; solveTogether() }
        b.until("Žan is called to the lake") { it.friend.letter?.callsTo == "reeds" }
        b.on { answerCall() }
        listOf(a, b).forEach { it.until("the puzzle begins") { s -> s.screen == Screen.PUZZLE } }
        withTimeout(90_000) {
            while (listOf(a, b).any { it.state.value.puzzle?.state?.over != true }) {
                listOf(a, b).forEach { p -> p.on { state.value.puzzle?.let { run -> if (run.reads && !run.state.over && run.table?.myMove == null) follow(run.state.junction.signs.indexOf(run.state.junction.target)) } } }
                delay(100)
            }
        }
        assertEquals(a.state.value.puzzle!!.state.checksum(), b.state.value.puzzle!!.state.checksum())
        listOf(a, b).forEach { p ->
            p.until("the reeds are behind them") { "letters.reeds" in it.hero!!.doneSteps && it.spoils.isNotEmpty() }
            p.on { leaveFight() }
        }

        // One house, one garden and one museum. They travel over the list of steps, and the server knows nothing about them.
        a.on { travel("home"); home.add("garden"); home.plant(2, "cucumber") }
        b.until("the garden is there for both") { s -> "garden" in world.rooms(s.hero!!) && world.beds(s.hero!!)[2]?.by == "Ana" }
        b.on { travel("museum"); home.donate(if (state.value.hero!!.count("coal") > 0) "coal" else "salt") }
        a.until("the museum has something from Žan") { s -> s.hero!!.marks.any { it.step.startsWith("gave.") && it.by == "Žan" } }

        // An explanation and the timer
        b.on { askFriend("ぬ") }
        a.until("a question arrives") { it.friend.letter?.helps?.any { h -> !h.mine && h.card == "ぬ" } == true }
        a.on { explain(state.value.friend.letter!!.helps.single(), "Noodles with a loop") }
        b.until("the answer is a note") { it.study.notes["ぬ"]?.text == "Noodles with a loop" }
        b.on { startTimer(15) }
        a.until("the timer runs for Ana") { it.timer?.shared == true && it.timer?.minutes == 15 }
        a.on { stopTimer() }
        b.until("and ends for both") { it.timer == null }
        a.until("the last request is through") { !it.busy }

        a.on { inviteDevice() }
        a.until("a code for the computer") { it.deviceCode != null }
        val computer = game("", ready = false)
        computer.on { claim(a.state.value.deviceCode!!) }
        computer.until("the character arrives") { it.hero != null }
        assertEquals(a.state.value.hero!!.name, computer.state.value.hero!!.name)
        assertEquals(a.state.value.hero!!.xp, computer.state.value.hero!!.xp)
        assertTrue("the house came along", "garden" in world.rooms(computer.state.value.hero!!))
        a.on { desk.write("あ", "an apple") }
        a.on { setVisible(false) }
        computer.until("the lessons arrive") { it.study.lessons.size == a.state.value.study.lessons.size }
        a.on { setVisible(true) }
        b.on { leaveFriend() }
        a.until("alone again") { it.hero!!.friend == null }
        scope.cancel()
        door.stop(0)
    }

    /** The last regions bring new names for ways, puzzles, things and cards, and the server has to let all of them through. */
    @Test
    fun `the coast works over the real server functions as well`() = runBlocking {
        val target = System.getenv("TABIJI_TEST_SERVER").orEmpty()
        assumeTrue("no server", target.isNotEmpty())
        val door = door(target)
        val main = Dispatchers.Default.limitedParallelism(1)
        val scope = CoroutineScope(main)
        val teacher = Lessons.load()
        suspend fun game(name: String, style: Style): Controller = withContext(main) {
            val memory = FakeMemory(name)
            val hero = world.create(name, Look(), style, Difficulty.NORMAL, Reading.NEW).hero
            val done = listOf("boar", "letters", "wheel", "hill", "empty").flatMap { q -> listOf(Done("start.$q")) + world.content.quests.getValue(q).steps.map { Done(it.id) } } +
                Done("start.lantern") + world.content.quests.getValue("lantern").steps.takeWhile { it.id != "lantern.stones" }.map { Done(it.id) }
            memory.write(Memory.HERO, Saves.write(hero.copy(place = "forum", known = world.content.places.keys, learned = teacher.chapters.map { "chapter.${it.id}" }.toSet(), unlocked = world.content.unlocks.map { it.id }.toSet(), xp = 9000, done = done,
                bag = mapOf("remedy" to 9, "draught.fire_master" to 2, "sword.raimei_fine" to 1), worn = mapOf(io.github.abecedapo.tabiji.world.Slot.WEAPON to "${if (style == Style.BOW) "bow" else "sword"}.star_fine", io.github.abecedapo.tabiji.world.Slot.BODY to "mail.bronze_fine", io.github.abecedapo.tabiji.world.Slot.HEAD to "helm.bronze_fine"))))
            memory.write(Memory.STUDY, Study.write(Study(lessons = teacher.lessons.map { it.id }.toSet())))
            Controller(memory, SupabaseTransport("http://127.0.0.1:${door.address.port}", "test"), scope, Dispatchers.IO.limitedParallelism(1), world) { System.nanoTime() }
        }
        suspend fun Controller.on(act: Controller.() -> Unit) = withContext(main) { act() }
        suspend fun Controller.until(what: String, fine: (GameState) -> Boolean) = try {
            withTimeout(30_000) { while (!fine(state.value)) delay(50) }
        } catch (e: Exception) {
            throw AssertionError("$what: ${state.value.let { "${it.screen} ${it.problem} ${it.friend}" }}", e)
        }
        val a = game("Ana", Style.BLADE)
        val b = game("Žan", Style.BOW)
        a.on { inviteFriend() }
        a.until("a code") { it.friend.code != null }
        b.on { acceptFriend(a.state.value.friend.code!!) }
        listOf(a, b).forEach { p -> p.until("a friend") { it.hero!!.friend != null && it.friendHere } }
        a.on { give("draught.fire_master", 1, "") }
        b.until("the bottle arrives") { it.friend.gifts.any { g -> !g.mine && g.item == "draught.fire_master" } }
        b.on { unwrap(state.value.friend.gifts.first { !it.mine }); drink("draught.fire_master") }
        assertEquals("draught.fire_master", b.state.value.hero!!.draught)

        a.on { solveTogether() }
        b.until("Žan is called to the stones") { it.friend.letter?.callsTo == "stones" }
        b.on { answerCall() }
        listOf(a, b).forEach { it.until("the stones talk") { s -> s.screen == Screen.PUZZLE } }
        withTimeout(90_000) {
            while (listOf(a, b).any { it.state.value.puzzle?.state?.over != true }) {
                listOf(a, b).forEach { p -> p.on { state.value.puzzle?.let { run -> if (run.reads && !run.state.over && run.table?.myMove == null) follow(run.state.junction.signs.indexOf(run.state.junction.target)) } } }
                delay(100)
            }
        }
        assertEquals(a.state.value.puzzle!!.state.checksum(), b.state.value.puzzle!!.state.checksum())
        listOf(a, b).forEach { p -> p.until("the stairs are open") { "lantern.stones" in it.hero!!.doneSteps && it.spoils.isNotEmpty() }; p.on { leaveFight() } }

        a.on { delveTogether("flood") }
        b.until("Žan is called to the halls") { it.friend.letter?.callsTo == "flood" }
        b.on { answerCall() }
        listOf(a, b).forEach { it.until("they are in the halls") { s -> s.screen == Screen.DELVE } }
        withTimeout(120_000) {
            while (listOf(a, b).any { it.state.value.delve?.state?.over != true }) {
                listOf(a, b).forEach { p ->
                    p.on {
                        val run = state.value.delve ?: return@on
                        val s = run.state
                        val fight = s.fight
                        when {
                            s.over || run.moved != null || run.seat !in s.seats -> Unit
                            state.value.asking != null -> answerSkill(state.value.asking!!.question.right)
                            fight != null -> fight.intent.let { i -> choose(if (i is Intent.Heavy) Choice.entries.first { it.braces == i.direction } else if (fight.faded || i == Intent.Harden || fight.enemy.defense > 60) Choice.BREAK else Fight.choicesFor(fight, run.seat).first()) }
                            else -> delve(if (s.lock != null) "${s.lock!!.right}" else "0")
                        }
                    }
                }
                delay(100)
            }
        }
        assertEquals(a.state.value.delve!!.state.checksum(), b.state.value.delve!!.state.checksum())
        listOf(a, b).forEach { p -> p.until("both are paid for the halls") { it.spoils.isNotEmpty() }; p.on { leaveFight() } }
        b.until("the last request is through") { !it.busy }
        b.on { askFriend("g:なければならない") }
        b.until("the question is sent") { !it.busy }
        assertEquals(null, b.state.value.problem)
        a.until("a question about grammar arrives") { it.friend.letter?.helps?.any { h -> !h.mine && h.card == "g:なければならない" } == true }
        scope.cancel()
        door.stop(0)
    }

    /** Four phones that only know each other through the list of friends finish a way with a boss at its end. */
    @Test
    fun `four friends find each other, trade, duel and beat the guardian over the real server functions`() = runBlocking {
        val target = System.getenv("TABIJI_TEST_SERVER").orEmpty()
        assumeTrue("no server", target.isNotEmpty())
        val door = door(target)
        val main = Dispatchers.Default.limitedParallelism(1)
        val scope = CoroutineScope(main)
        val teacher = Lessons.load()
        suspend fun game(name: String, style: Style): Controller = withContext(main) {
            val memory = FakeMemory(name)
            val hero = world.create(name, Look(), style, Difficulty.NORMAL, Reading.NEW).hero
            val done = listOf("boar", "letters", "wheel", "hill", "empty", "rod").flatMap { q -> listOf(Done("start.$q")) + world.content.quests.getValue(q).steps.map { Done(it.id) } }
            memory.write(Memory.HERO, Saves.write(hero.copy(place = if (name == "Ana") "minehead" else "square", known = world.content.places.keys, learned = teacher.chapters.map { "chapter.${it.id}" }.toSet(), unlocked = world.content.unlocks.map { it.id }.toSet(), xp = 9000, coins = 100, done = done,
                bag = mapOf("remedy" to 9, "branch.oak" to 5), worn = mapOf(io.github.abecedapo.tabiji.world.Slot.WEAPON to "${if (style == Style.BOW) "bow" else "sword"}.star_fine", io.github.abecedapo.tabiji.world.Slot.BODY to "mail.bronze_fine", io.github.abecedapo.tabiji.world.Slot.HEAD to "helm.bronze_fine"))))
            memory.write(Memory.STUDY, Study.write(Study(lessons = teacher.lessons.map { it.id }.toSet())))
            Controller(memory, SupabaseTransport("http://127.0.0.1:${door.address.port}", "test"), scope, Dispatchers.IO.limitedParallelism(1), world) { System.nanoTime() }
        }
        suspend fun Controller.on(act: Controller.() -> Unit) = withContext(main) { act() }
        suspend fun Controller.until(what: String, fine: (GameState) -> Boolean) = try {
            withTimeout(30_000) { while (!fine(state.value)) delay(50) }
        } catch (e: Exception) {
            throw AssertionError("$what: ${state.value.let { "${it.screen} ${it.problem} ${it.conflict} ${it.busy} ${it.friend.connected} ${it.circle}" }}", e)
        }
        suspend fun Controller.done(what: String, act: Controller.() -> Unit) { until("$what, before it") { !it.busy }; on(act); until(what) { !it.busy }; assertEquals(what, null, state.value.problem) }
        val all = listOf(game("Ana", Style.BLADE), game("Žan", Style.BOW), game("Cene", Style.BLADE), game("Dana", Style.BOW))
        val (a, b, c, d) = all
        all.forEach { p -> p.until("the server knows them") { it.friend.connected }; p.on { open(Screen.FRIENDS) } }
        a.until("Ana has an ID") { it.circle.me.tag.length == 8 }
        for (p in listOf(b, c, d)) {
            p.done("looking for Ana") { circle.find(a.state.value.circle.me.tag.lowercase().chunked(4).joinToString("-")) }
            p.done("asking Ana") { circle.askFor(state.value.circle.found!!.single(), "From the harbour, 港") }
        }
        a.until("three requests") { it.circle.asked.size == 3 }
        assertEquals("From the harbour, 港", a.state.value.circle.asked[0].note)
        repeat(3) { a.done("saying yes") { circle.reply(state.value.circle.asked.first(), true) } }
        a.until("three friends") { it.circle.friends.size == 3 && it.circle.asked.isEmpty() }
        b.until("Ana is a friend") { it.circle.friends.singleOrNull()?.card?.place == "minehead" }
        fun Controller.friend(name: String) = state.value.circle.friends.first { it.name == name }

        // Names, words, things
        a.done("a user name") { circle.handle("Ana_K") }
        a.done("some words") { circle.profile(about = "I like rain and 雨.") }
        b.until("Žan reads them") { it.circle.friends.single().let { f -> f.handle == "ana_k" && f.about == "I like rain and 雨." } }
        b.on { circle.chat(friend("Ana")); circle.say("おはよう! \"Ready?\""); circle.say("Second") }
        a.until("a message for Ana") { it.circle.friends.first { f -> f.name == "Žan" }.unread == 2 }
        a.on { circle.chat(friend("Žan")) }
        a.until("the words are there") { it.circle.chats.values.singleOrNull()?.map { m -> m.text } == listOf("おはよう! \"Ready?\"", "Second") }
        a.on { give("branch.oak", 2, "Für dich", friend("Cene").id) }
        c.until("a gift from a friend") { it.friend.gifts.any { g -> !g.mine && g.note == "Für dich" } && "Ana" in it.circle.circle!!.givers.values }
        c.on { unwrap(state.value.friend.gifts.first { !it.mine }) }
        a.on { circle.offer(friend("Dana"), "branch.oak", 1, "coins", 40); open(Screen.FRIENDS) }
        d.until("an offer") { it.circle.offers.size == 1 }
        d.on { circle.agree(state.value.circle.offers.single()) }
        a.until("the trade is done for Ana") { it.hero!!.deals.isEmpty() && it.hero!!.coins == 140 }
        d.until("the trade is done for Dana") { it.hero!!.deals.isEmpty() && it.hero!!.coins == 60 && it.hero!!.count("branch.oak") == 6 }

        // A contest that friends can see
        a.on { arena.open(io.github.abecedapo.tabiji.rules.Discipline.FISHING); repeat(3) { arena.cast(); while (state.value.contest!!.line?.over == false) arena.hand(Angling.best(state.value.contest!!.line!!)); arena.next() }; open(Screen.FRIENDS) }
        b.on { open(Screen.FRIENDS) }
        b.until("Ana stands in the table") { it.circle.circle!!.scores.singleOrNull()?.points == a.state.value.contest!!.sum }

        // A duel
        b.on { duel(friend("Ana")) }
        a.until("a call to a duel") { it.circle.circle!!.calls.singleOrNull()?.foe == "duel" }
        a.on { joinCall(state.value.circle.circle!!.calls.single()) }
        listOf(a, b).forEach { p -> p.until("they stand opposite each other") { it.duel?.waiting == false } }
        withTimeout(90_000) {
            while (listOf(a, b).any { it.state.value.duel?.state?.over != true }) {
                listOf(a, b).forEach { p -> p.on { state.value.duel?.let { run -> if (!run.state.over && run.moved == null) strikeDuel(if (run.state.duelists[run.seat].focus >= 4) Choice.WORD else run.state.duelists[run.seat].lean) } } }
                delay(100)
            }
        }
        assertEquals(a.state.value.duel!!.state.checksum(), b.state.value.duel!!.state.checksum())
        listOf(a, b).forEach { p -> p.until("both are paid for the duel") { it.duel!!.news.isNotEmpty() }; p.on { leaveDuel() } }

        // Four in the mine, and the guardian at its end
        // Now and then a party falls. Then it is called once more.
        var tries = 0
        while (true) {
        assertTrue("the guardian is beaten", tries++ < 3)
        all.forEach { it.on { open(Screen.FRIENDS) } }
        a.done("calling everybody") { callParty("deep", state.value.circle.friends) }
        for (p in listOf(b, c, d)) {
            p.until("a call to the mine") { it.circle.circle!!.calls.any { call -> call.foe == "deep" } }
            p.done("coming along") { joinCall(state.value.circle.circle!!.calls.first { it.foe == "deep" }) }
        }
        a.until("all four are there") { it.circle.party?.members?.size == 4 }
        a.done("the start") { circle.start() }
        all.forEach { it.until("they are in the mine") { s -> s.screen == Screen.DELVE && s.delve?.state?.party?.size == 4 } }
        withTimeout(240_000) {
            while (all.any { it.state.value.delve?.state?.over != true }) {
                all.forEach { p ->
                    p.on {
                        val run = state.value.delve ?: return@on
                        val s = run.state
                        val fight = s.fight
                        when {
                            s.over || run.moved != null || run.seat !in s.seats -> Unit
                            !run.entered -> enterDelve()
                            state.value.asking != null -> answerSkill(state.value.asking!!.question.right)
                            fight != null -> fight.intent.let { i -> val me = fight.fighters[run.seat]; val can = Fight.choicesFor(fight, run.seat); choose(if (i is Intent.Heavy) Choice.entries.first { it.braces == i.direction } else if (Choice.POTION in can && me.hp * 5 < me.maxHp * 2) Choice.POTION else if (Choice.WORD in can && !fight.faded) Choice.WORD else if (fight.faded || i == Intent.Harden || fight.enemy.defense > 60) Choice.BREAK else can.first()) }
                            else -> delve(if (s.lock != null) "${s.lock!!.right}" else "0")
                        }
                    }
                }
                delay(100)
            }
        }
        assertEquals(1, all.map { it.state.value.delve!!.state.checksum() }.toSet().size)
        val beaten = a.state.value.delve!!.state.end.toString() == "CLEARED"
        all.forEach { p -> p.until("everybody is paid") { it.spoils.isNotEmpty() }; p.on { leaveFight() } }
        if (beaten) break
        }
        assertEquals("a guest stands again where they were", "square", d.state.value.hero!!.place)

        // One has had enough, and one gets a new phone
        c.on { open(Screen.FRIENDS) }
        c.until("Cene sees Ana") { it.circle.friends.isNotEmpty() }
        c.done("blocking") { circle.block(friend("Ana").id, true) }
        a.on { open(Screen.FRIENDS) }
        a.until("one friend less") { it.circle.friends.size == 2 }
        a.done("searching in vain") { circle.find(c.state.value.circle.me.tag) }
        assertEquals(emptyList<Any>(), a.state.value.circle.found)
        d.done("a code to write down") { circle.makeRecovery() }
        d.on { setVisible(false) }
        delay(2_000)
        val new = withContext(main) { Controller(FakeMemory(""), SupabaseTransport("http://127.0.0.1:${door.address.port}", "test"), scope, Dispatchers.IO.limitedParallelism(1), world) { System.nanoTime() } }
        new.on { recover(d.state.value.circle.recovery!!.lowercase().chunked(5).joinToString(" ")) }
        new.until("Dana is back") { it.hero?.name == "Dana" && it.circle.friends.singleOrNull()?.name == "Ana" }
        scope.cancel()
        door.stop(0)
    }
}
