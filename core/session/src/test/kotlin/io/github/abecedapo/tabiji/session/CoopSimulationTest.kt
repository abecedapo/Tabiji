package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.learn.Lessons
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Trait
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.RULES_VERSION
import io.github.abecedapo.tabiji.world.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Random

class CoopSimulationTest {
    private class Phone(val identity: Identity, val line: FlakyTransport, var client: FightClient)

    private fun table(server: InMemoryServer, seed: Long, size: Int, trouble: Int, random: Random): List<Phone> {
        server.nextSeed = seed
        val ids = List(size) { server.register("P$it") }
        val first = server.create(ids[0], RULES_VERSION, size, fighter(seed, 0))
        return ids.mapIndexed { i, id ->
            val info = if (id == ids[0]) first else server.join(id, first.code, RULES_VERSION, fighter(seed, i))
            val line = FlakyTransport(server, random, trouble)
            Phone(id, line, CoopClient(line, id, info, FightRounds()))
        }
    }

    /** Everyone brings different strength, and the last one is an old game that sends none. */
    private fun fighter(seed: Long, seat: Int): Card? =
        if (seat == 3) null else Card("P$seat", loadout = Loadout(health = 50 + (seed % 30).toInt() + seat * 7, attack = 18 + seat * 3, critical = 5 * seat, potions = 1 + seat, skills = if (seat % 2 == 0) Choice.JAPANESE.toSet() else emptySet(), traits = if (seat == 1) setOf(Trait.SECOND, Trait.FIRST) else emptySet()))

    private fun Phone.chooseSomething(random: Random) {
        val view = client.view()
        if (!view.playing || view.myChoice != null) return
        val options = Fight.choicesFor(view.fight, view.info.seat)
        if (options.isNotEmpty()) client.choose(view.fight.round, options[random.nextInt(options.size)])
    }

    @Test
    fun `phones on a bad connection always end in the same state`() {
        var restarts = 0
        var automatic = 0
        repeat(5000) { n ->
            val random = Random(n.toLong())
            val server = InMemoryServer()
            val size = 2 + n % 3
            val phones = table(server, seed = n * 31L, size, trouble = random.nextInt(45), random)
            var steps = 0
            while (phones.any { !it.client.view().fight.over }) {
                if (++steps > 20_000) fail("fight $n never ended")
                server.nowSeconds += random.nextInt(3)
                val phone = phones[random.nextInt(size)]
                if (random.nextInt(400) == 0) phone.line.offline = !phone.line.offline
                if (phone.line.offline && random.nextInt(60) == 0) phone.line.offline = false
                if (random.nextInt(150) == 0) {
                    // The app was closed and opened again.
                    phone.client = CoopClient(phone.line, phone.identity, phone.client.info, FightRounds())
                    restarts++
                }
                if (random.nextInt(4) == 0) phone.chooseSomething(random)
                phone.client.tick()
            }
            val rows = server.poll(phones[0].identity, phones[0].client.info.sessionId, 0).actions
            automatic += rows.count { it.automatic }
            var reference = Fight.start(n * 31L, List(size) { fighter(n * 31L, it)?.loadout ?: Loadout() })
            while (!reference.over) {
                val round = reference.round
                reference = Fight.resolve(reference, rows.filter { it.round == round }.associate { it.seat to Choice.of(it.move) }).state
            }
            phones.forEach { assertEquals("fight $n", reference.checksum(), it.client.view().fight.checksum()) }
        }
        println("restarts=$restarts automatic guards=$automatic")
        assertTrue(restarts > 1000 && automatic > 1000)
    }

    @Test
    fun `a phone that calculated wrong repairs itself`() {
        repeat(300) { n ->
            val random = Random(n.toLong())
            val server = InMemoryServer()
            val phones = table(server, n.toLong(), 2, trouble = 10, random)
            repeat(12) { phones.forEach { it.chooseSomething(random); it.client.tick() } }
            if (phones[1].client.view().fight.over) return@repeat
            phones[1].client.damageStateForTest { s ->
                s.copy(fighters = s.fighters.map { it.copy(potions = it.potions + 1) })
            }
            assertNotEquals(phones[0].client.view().fight.potions(), phones[1].client.view().fight.potions())
            repeat(400) { server.nowSeconds++; phones.forEach { it.chooseSomething(random); it.client.tick() } }
            assertTrue(phones.all { it.client.view().fight.over })
            assertEquals(phones[0].client.view().fight.checksum(), phones[1].client.view().fight.checksum())
        }
    }

    private class Boat(val identity: Identity, val line: FlakyTransport, var client: CrossingClient)

    /** The goal of this phase: two players at different levels finish a shared puzzle. */
    @Test
    fun `two readers at different levels cross the reeds on a bad connection`() {
        val lessons = Lessons.load()
        val rules = listOf("hiragana", "katakana").map { CrossingRounds(lessons, it) }
        val levels = listOf(emptyList(), listOf("h1", "k1"), listOf("h1", "h2", "h3", "k1", "k2"), lessons.lessons.map { it.id })
        var slips = 0
        repeat(1500) { n ->
            val random = Random(n.toLong())
            val server = InMemoryServer()
            server.nextSeed = n * 17L
            val rule = rules[n % 2]
            val cards = List(2) { Card("P$it", lessons = levels[random.nextInt(4)]) }
            val ids = List(2) { server.register("P$it") }
            val first = server.create(ids[0], rule.version, 2, cards[0])
            val boats = ids.mapIndexed { i, id ->
                val info = if (i == 0) first else server.join(id, first.code, rule.version, cards[1])
                val line = FlakyTransport(server, random, random.nextInt(40))
                Boat(id, line, CoopClient(line, id, info, rule))
            }
            var steps = 0
            while (boats.any { !it.client.view().over }) {
                if (++steps > 10_000) fail("crossing $n never ended")
                val boat = boats[random.nextInt(2)]
                if (random.nextInt(60) == 0) boat.client = CoopClient(boat.line, boat.identity, boat.client.info, rule)
                val view = boat.client.view()
                // Only the reader has something to choose. The other one's taps change nothing.
                if (view.playing && view.myMove == null && random.nextInt(3) == 0) {
                    val state = view.state
                    boat.client.move(view.round, if (random.nextInt(4) == 0) "${random.nextInt(3)}" else "${state.junction.signs.indexOf(state.junction.target)}")
                }
                server.nowSeconds += 5
                boat.client.tick()
            }
            val (a, b) = boats.map { it.client.view() }
            assertEquals(a.checksum, b.checksum)
            assertTrue(a.results.all { it.reader in 0..1 } && a.state.seen.distinct().size == 6)
            slips += a.state.slips
        }
        assertTrue(slips > 500)
    }

    @Test
    fun `two people land every master, one watching and one holding`() = io.github.abecedapo.tabiji.world.Content.load().masters.values.forEach { (_, master) ->
        val rule = HaulRounds(master.temper)
        var landed = 0
        repeat(800) { n ->
            val random = Random(n.toLong())
            val server = InMemoryServer().also { it.nextSeed = n * 23L }
            val ids = List(2) { server.register("P$it") }
            val first = server.create(ids[0], rule.version, 2, Card("P0"))
            val phones = ids.mapIndexed { i, id ->
                val info = if (i == 0) first else server.join(id, first.code, rule.version, Card("P1"))
                FlakyTransport(server, random, random.nextInt(40)).let { it to CoopClient(it, id, info, rule) }
            }
            val held = mutableSetOf<Int>()
            var steps = 0
            while (phones.any { !it.second.view().over }) {
                if (++steps > 20_000) fail("haul $n never ended")
                val seat = random.nextInt(2)
                val client = phones[seat].second
                val view = client.view()
                if (view.playing && !view.over && view.myMove == null && seat == view.state.holder) {
                    held += seat
                    client.move(view.round, "${Angling.best(view.state.line).ordinal}")
                }
                server.nowSeconds += 5
                client.tick()
            }
            val (a, b) = phones.map { it.second.view() }
            assertEquals(a.checksum, b.checksum)
            assertEquals("both of them hold the line", setOf(0, 1), held)
            if (a.state.landed) landed++
        }
        println("landed together: ${landed / 8}%")
        assertTrue(landed > 720)
    }

    @Test
    fun `friends walk through both ways below on a bad connection, and one who leaves does not stop the other`() = listOf("gallery" to "deep", "flood" to "throne").forEachIndexed { cave, (short, long) ->
        val lessons = io.github.abecedapo.tabiji.learn.Lessons.load().lessons.map { it.id }
        var cleared = 0
        var alone = 0
        repeat(500) { n ->
            val random = Random(n.toLong())
            val rule = DelveRounds(Delve.id(if (n % 4 == 0) short else long, if (n % 4 == 0) 0 else n % 3))
            val server = InMemoryServer().also { it.nextSeed = n * 29L }
            val size = 2 + n % 2
            val ids = List(size) { server.register("P$it") }
            fun card(i: Int) = Card("P$i", loadout = (if (cave == 0) Loadout(health = 118, attack = 44, defense = 50, potions = 3) else Loadout(health = 150, attack = 58, defense = 86, critical = 16, healing = 40, potions = 3)).copy(skills = Choice.JAPANESE.toSet()), lessons = lessons.take(if (i == 0) lessons.size else 10 * i))
            val first = server.create(ids[0], rule.version, size, card(0))
            val phones = ids.mapIndexed { i, id ->
                val info = if (i == 0) first else server.join(id, first.code, rule.version, card(i))
                FlakyTransport(server, random, random.nextInt(35)).let { it to CoopClient(it, id, info, rule) }
            }
            val quits = n % 5 == 0
            val read = mutableSetOf<Int>()
            var steps = 0
            while (phones.withIndex().any { (i, p) -> !p.second.view().over && !(quits && i == 1) }) {
                if (++steps > 40_000) fail("mine $n never ended at ${phones[0].second.view().state}")
                val seat = random.nextInt(size)
                val client = phones[seat].second
                val view = client.view()
                server.nowSeconds += 2
                // One of them closes the game somewhere in the middle and never comes back.
                if (quits && seat == 1 && view.playing && view.round > 6) { if (view.over.not()) alone = maxOf(alone, 1); continue }
                if (view.playing && !view.over && view.myMove == null && seat in view.state.seats) {
                    val s = view.state
                    s.lock?.let { read += it.reader }
                    val f = s.fight
                    client.move(view.round, when {
                        f != null -> {
                            val can = Fight.choicesFor(f, seat)
                            val i = f.intent
                            when {
                                i is Intent.Heavy -> can.first { it.braces == i.direction }
                                Choice.POTION in can && f.fighters[seat].hp < 45 -> Choice.POTION
                                Choice.SHIELD in can && i == Intent.Seal -> Choice.SHIELD
                                f.breed.bows && i == Intent.Harden -> Choice.GUARD
                                i == Intent.Harden && f.breed.shocks > 0 -> Choice.BREAK
                                Choice.SPELL in can -> Choice.SPELL
                                Choice.COUNTER in can -> Choice.COUNTER
                                f.breed.chips > 0 && f.enemy.defense > 40 -> Choice.BREAK
                                else -> Choice.ATTACK
                            }.wire
                        }
                        s.lock != null -> "${s.lock!!.right}"
                        else -> "${random.nextInt(2)}"
                    })
                }
                client.tick()
            }
            repeat(40) { phones.forEachIndexed { i, p -> if (!(quits && i == 1)) p.second.tick() } }
            val views = phones.filterIndexed { i, _ -> !(quits && i == 1) }.map { it.second.view() }
            assertEquals("mine $n", 1, views.map { it.checksum }.toSet().size)
            assertTrue(views.none { it.trouble == Trouble.DISAGREEMENT })
            if (views[0].state.end == DelveEnd.CLEARED) cleared++
            if (views[0].state.end == DelveEnd.CLEARED && !quits && size == 2) assertEquals("both of them read a door", setOf(0, 1), read + if (n % 4 == 0) setOf(0, 1) else emptySet())
            assertTrue("the server takes at most 200 rounds", views.all { it.round <= 150 })
        }
        println("$long cleared together: ${cleared / 5}%")
        assertTrue(cleared > 350 && alone == 1)
    }

    private fun io.github.abecedapo.tabiji.rules.FightState.potions() = fighters.map { it.potions }

    @Test
    fun `a missing friend guards after thirty seconds, not before`() {
        val server = InMemoryServer()
        val phones = table(server, 4, 2, trouble = 0, Random(1))
        phones.forEach { it.client.tick() }
        phones[0].client.choose(1, Choice.ATTACK)
        phones[0].client.tick()
        server.nowSeconds += 29
        repeat(3) { phones[0].client.tick() }
        assertEquals(1, phones[0].client.view().fight.round)
        assertEquals(listOf(1), phones[0].client.view().waitingFor)
        server.nowSeconds += 1
        repeat(3) { phones[0].client.tick() }
        assertEquals(2, phones[0].client.view().fight.round)
    }

    @Test
    fun `a fallen player is not left alone in the fight`() {
        var fallen = 0
        repeat(200) { n ->
            val random = Random(n.toLong())
            val server = InMemoryServer()
            val phones = table(server, n * 11L, 2, trouble = 0, random)
            while (phones.none { it.client.view().fight.over } && phones[0].client.view().fight.fighters[0].standing) phones.forEach { it.chooseSomething(random); it.client.tick(); server.nowSeconds++ }
            if (phones[0].client.view().fight.over) return@repeat
            fallen++
            // The other one closes the game now.
            repeat(1500) { server.nowSeconds++; phones[0].client.tick() }
            assertTrue("the fight goes on by itself to its end", phones[0].client.view().fight.over)
        }
        println("fallen and left alone: $fallen")
        assertTrue(fallen > 20)
    }

    @Test
    fun `losing the connection shows, keeps the choice and recovers`() {
        val server = InMemoryServer()
        val phones = table(server, 4, 2, trouble = 0, Random(1))
        phones.forEach { it.client.tick() }
        phones[0].line.offline = true
        phones[0].client.choose(1, Choice.BREAK)
        val lost = phones[0].client.tick()
        assertEquals(Trouble.RECONNECTING, lost.trouble)
        assertEquals(Choice.BREAK, lost.myChoice)
        phones[1].client.choose(1, Choice.ATTACK)
        phones[1].client.tick()
        phones[0].line.offline = false
        val back = phones[0].client.tick()
        assertEquals(Trouble.NONE, back.trouble)
        assertEquals(2, back.fight.round)
    }

    @Test
    fun `joining checks the code, the seats and the version`() {
        val server = InMemoryServer()
        val (a, b, c) = List(3) { server.register("P$it") }
        val info = server.create(a, 1, 2)
        fun reason(block: () -> Unit) = try { block(); null } catch (e: SessionException) { e.reason }
        assertEquals(SessionException.Reason.CODE_NOT_FOUND, reason { server.join(b, "NOPE", 1) })
        assertEquals(SessionException.Reason.OTHER_VERSION, reason { server.join(b, info.code, 2) })
        assertEquals(1, server.join(b, info.code, 1).seat)
        assertEquals("joining twice keeps the seat", 1, server.join(b, info.code, 1).seat)
        assertEquals(SessionException.Reason.SESSION_FULL, reason { server.join(c, info.code, 1) })
        assertFalse(server.fillMissing(a, info.sessionId, 1))
    }
}
