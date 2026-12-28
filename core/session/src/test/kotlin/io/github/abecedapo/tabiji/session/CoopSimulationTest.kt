package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.rules.Choice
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
    private class Phone(val identity: Identity, val line: FlakyTransport, var client: CoopClient)

    private fun table(server: InMemoryServer, seed: Long, size: Int, trouble: Int, random: Random): List<Phone> {
        server.nextSeed = seed
        val ids = List(size) { server.register("P$it") }
        val first = server.create(ids[0], RULES_VERSION, size, fighter(seed, 0))
        return ids.mapIndexed { i, id ->
            val info = if (id == ids[0]) first else server.join(id, first.code, RULES_VERSION, fighter(seed, i))
            val line = FlakyTransport(server, random, trouble)
            Phone(id, line, CoopClient(line, id, info))
        }
    }

    /** Everyone brings different strength, and the last one is an old game that sends none. */
    private fun fighter(seed: Long, seat: Int): Card? =
        if (seat == 3) null else Card("P$seat", loadout = Loadout(health = 50 + (seed % 30).toInt() + seat * 7, attack = 18 + seat * 3, critical = 5 * seat, potions = 1 + seat))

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
                    phone.client = CoopClient(phone.line, phone.identity, phone.client.info)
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
                reference = Fight.resolve(reference, rows.filter { it.round == round }.associate { it.seat to it.choice }).state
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
