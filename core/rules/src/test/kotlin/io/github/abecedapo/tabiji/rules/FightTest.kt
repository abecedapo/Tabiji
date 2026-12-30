package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FightTest {
    private fun play(seed: Long, players: Int, pick: (FightState, Int) -> Choice): FightState {
        var state = Fight.start(seed, players)
        while (!state.over) {
            state = Fight.resolve(state, state.activeSeats.associateWith { pick(state, it) }).state
        }
        return state
    }

    /** Someone who reads the intent and talks to their friend. */
    private fun careful(state: FightState, seat: Int): Choice {
        val me = state.fighters[seat]
        val intent = state.intent
        if (intent is Intent.Heavy) return Choice.entries.first { it.braces == intent.direction }
        if (Choice.POTION in Fight.choicesFor(state, seat) && me.hp <= 24) return Choice.POTION
        if (intent == Intent.Harden) return Choice.BREAK
        return Choice.ATTACK
    }

    private fun winRate(players: Int, pick: (FightState, Int) -> Choice): Int {
        val n = 4000
        return (1..n).count { play(it * 7919L, players, pick).outcome == Outcome.WON } * 100 / n
    }

    @Test
    fun `same seed and choices give the same fight`() {
        repeat(500) { n ->
            val a = Random(n.toLong())
            val b = Random(n.toLong())
            val pick = { r: Random -> { s: FightState, seat: Int -> Fight.choicesFor(s, seat).let { it[r.nextInt(it.size)] } } }
            assertEquals(play(n.toLong(), 1 + n % 4, pick(a)).checksum(), play(n.toLong(), 1 + n % 4, pick(b)).checksum())
        }
    }

    @Test
    fun `a known fight never changes without a new rules version`() {
        val end = play(20261228L, 2, ::careful)
        assertEquals("version 5", 5, RULES_VERSION)
        assertEquals(KNOWN, "${end.outcome} ${end.round} ${end.checksum()}")
    }

    @Test
    fun `some blows carry a sign, and reading it is worth more than a guard`() {
        val reader = Loadout(signs = true)
        var written = 0
        var strikes = 0
        repeat(400) { n ->
            var s = Fight.start(n.toLong(), listOf(reader, Loadout()), Breed.BOAR)
            while (!s.over) {
                val i = s.intent
                if (i is Intent.Strike) {
                    if (i.seat == 0) strikes++
                    assertTrue("nobody has to read who cannot", !i.written || i.seat == 0)
                    if (i.written) {
                        written++
                        assertTrue(s.sign(0) && !s.sign(1) && Choice.SHIELD in Fight.choicesFor(s, 0) && Choice.SHIELD !in Fight.choicesFor(s, 1))
                        fun lost(c: Choice) = s.fighters[0].hp - Fight.resolve(s, mapOf(0 to c, 1 to Choice.GUARD)).state.fighters[0].hp
                        assertTrue("${lost(Choice.SHIELD)} ${lost(Choice.GUARD)}", lost(Choice.SHIELD) * 10 in lost(Choice.GUARD) * 4..lost(Choice.GUARD) * 6 || s.fighters[0].hp < 20)
                        assertTrue(Fight.resolve(s, mapOf(0 to Choice.SHIELD, 1 to Choice.GUARD)).events.any { it is FightEvent.Read && it.seat == 0 })
                    }
                }
                s = Fight.resolve(s, s.activeSeats.associateWith { Choice.GUARD }).state
            }
        }
        assertTrue("$written of $strikes", written * 100 / strikes in 19..31)
    }

    @Test
    fun `order of arrival does not matter`() {
        val start = Fight.start(5, 2)
        val one = linkedMapOf(0 to Choice.ATTACK, 1 to Choice.BREAK)
        val two = linkedMapOf(1 to Choice.BREAK, 0 to Choice.ATTACK)
        assertEquals(Fight.resolve(start, one), Fight.resolve(start, two))
    }

    @Test
    fun `fights always end within ten rounds`() {
        repeat(2000) { n ->
            val r = Random(n.toLong())
            val end = play(n.toLong(), 1 + n % 4) { s, seat -> Fight.choicesFor(s, seat).let { it[r.nextInt(it.size)] } }
            assertTrue(end.over && end.round <= Fight.LAST_ROUND)
        }
    }

    @Test
    fun `heavy blows come every third round and only one phone shows the word`() {
        var state = Fight.start(11, 2)
        val seats = mutableListOf<Int>()
        while (!state.over) {
            val intent = state.intent
            assertEquals(state.round % 3 == 0, intent is Intent.Heavy)
            if (intent is Intent.Heavy) seats += intent.wordSeat
            state = Fight.resolve(state, state.activeSeats.associateWith { careful(state, it) }).state
        }
        assertTrue("both phones get a turn with the word: $seats", seats.toSet().size == 2)
    }

    @Test
    fun `a fallen fighter does not hold up the round`() {
        val start = Fight.start(3, 2)
        val state = start.copy(fighters = listOf(start.fighters[0], start.fighters[1].copy(hp = 0)))
        assertTrue(Fight.isComplete(state, mapOf(0 to Choice.GUARD)))
        assertTrue(Fight.choicesFor(state, 1).isEmpty())
    }

    @Test
    fun `an impossible choice counts as a guard`() {
        val start = Fight.start(8, 1)
        assertEquals(
            Fight.resolve(start, mapOf(0 to Choice.GUARD)),
            Fight.resolve(start, mapOf(0 to Choice.BRACE_LEFT)),
        )
    }

    @Test
    fun `checksum notices a single lost hit point`() {
        val s = Fight.start(1, 2)
        val changed = s.copy(fighters = listOf(s.fighters[0].copy(hp = 59), s.fighters[1]))
        assertNotEquals(s.checksum(), changed.checksum())
    }

    @Test
    fun `strength, protection and difficulty change a fight, and nothing can break it`() {
        fun rate(l: Loadout) = (1..2000).count { n ->
            var s = Fight.start(n * 7919L, listOf(l))
            while (!s.over) s = Fight.resolve(s, mapOf(0 to careful(s, 0))).state
            s.outcome == Outcome.WON
        } / 20
        val plain = rate(Loadout())
        assertTrue(rate(Loadout(attack = 28)) > plain && rate(Loadout(defense = 40, health = 80)) > plain)
        assertTrue(rate(Loadout(taken = 75)) > plain && rate(Loadout(taken = 125)) < plain)
        val broken = Fight.start(1, listOf(Loadout(-5, -5, -5, 900, -1, 0, 99, 0))).fighters[0]
        assertEquals(Loadout(1, 1, 0, 75, 10, 1, 5, 50), broken.loadout)
        assertEquals(5, broken.potions)
    }

    /** Same person, but the one with the word never says it out loud. */
    private fun silent(state: FightState, seat: Int): Choice {
        val intent = state.intent
        if (intent !is Intent.Heavy || intent.wordSeat == seat) return careful(state, seat)
        val braces = Choice.entries.filter { it.braces != null }
        return braces[((state.randomState ushr 8) % 3).toInt()]
    }

    @Test
    fun `reading and talking wins, mashing attack mostly does not`() {
        for (players in 1..4) {
            val careful = winRate(players, ::careful)
            val silent = winRate(players, ::silent)
            val mash = winRate(players) { s, seat ->
                if (Choice.ATTACK in Fight.choicesFor(s, seat)) Choice.ATTACK else Choice.GUARD
            }
            println("players=$players careful=$careful% silent=$silent% mash=$mash%")
            assertTrue("careful wins often: $careful", careful in 72..95)
            assertTrue("mashing is worse: $careful vs $mash", careful - mash >= 20)
            if (players > 1) assertTrue("talking pays off: $careful vs $silent", careful - silent >= 25)
        }
    }

    // ---- Other enemies

    private fun play(seed: Long, players: Int, breed: Breed, loadout: Loadout = Loadout(), pick: (FightState, Int) -> Choice): FightState {
        var s = Fight.start(seed, List(players) { loadout }, breed)
        while (!s.over) s = Fight.resolve(s, s.activeSeats.associateWith { pick(s, it) }).state
        return s
    }

    /** Uses what makes this enemy different. */
    private fun clever(state: FightState, seat: Int): Choice {
        val me = state.fighters[seat]
        val intent = state.intent
        val aimed = intent is Intent.Strike && intent.seat == seat
        if (intent is Intent.Heavy) return Choice.entries.first { it.braces == intent.direction }
        if (Choice.POTION in Fight.choicesFor(state, seat) && me.hp <= me.maxHp * 2 / 5) return Choice.POTION
        if (intent == Intent.Harden) return Choice.BREAK
        if (state.breed.soft < 100 && state.enemy.openRounds == 0) return Choice.BREAK
        if (aimed && state.breed.trips > 0 && state.enemy.hp > 3) return Choice.GUARD
        if (me.tied) return Choice.BREAK
        if (intent == Intent.Seal) return Choice.SHIELD
        if (state.breed.scatters && aimed && state.enemy.openRounds == 0) return Choice.GUARD
        if (state.breed.chips > 0 && state.enemy.defense > 40) return Choice.BREAK
        if (state.faded) return if (state.round % 4 == 0) Choice.BREAK else Choice.GUARD
        return Choice.ATTACK
    }

    @Test
    fun `every enemy rewards another way to fight`() {
        fun rate(breed: Breed, l: Loadout, players: Int = 1, pick: (FightState, Int) -> Choice) =
            (1..2500).count { play(it * 7919L, players, breed, l, pick).outcome == Outcome.WON } / 25
        val problems = mutableListOf<String>()
        fun assertTrue(say: String, fine: Boolean) { if (!fine) problems += say }
        val ready = Loadout(health = 78, attack = 28, defense = 28, critical = 12)
        // Everybody further away expects better gear, see ValleyTest and CoastTest.
        for (breed in Breed.all.values.takeWhile { it != Breed.KAPPA } + Breed.GUARDIAN) {
            val clever = rate(breed, ready, pick = ::clever)
            val careful = rate(breed, ready, pick = ::careful)
            val bare = rate(breed, Loadout(), pick = ::clever)
            val own = Loadout(health = 96, attack = 35, defense = 40, critical = 12)
            if (breed.next != null) {
                val words = own.copy(skills = Choice.JAPANESE.toSet(), traits = setOf(Trait.CLEAR, Trait.SECOND))
                fun reader(s: FightState, seat: Int): Choice = Choice.entries.filter { it in Fight.choicesFor(s, seat) }.let { can -> if (clever(s, seat) == Choice.POTION) null else listOf(Choice.SPELL, Choice.COUNTER).firstOrNull { it in can } } ?: clever(s, seat)
                val hard = rate(breed, own, pick = ::clever)
                println("${breed.id}: own gear $hard%, for two ${rate(breed, own, 2, ::clever)}%, for four ${rate(breed, own, 4, ::clever)}%, with words and traits ${rate(breed, words, pick = ::reader)}%, never reads ${rate(breed, own) { s, seat -> clever(s, seat).let { if (it == Choice.SHIELD) Choice.GUARD else it } }}%")
                assertTrue("${breed.id} is hard and fair: $hard", hard in 60..90)
                continue
            }
            println("${breed.id}: standard $bare%, equipped $clever%, for two ${rate(breed, ready, 2, ::clever)}%, for four ${rate(breed, ready, 4, ::clever)}%, without its trick $careful%")
            assertTrue("${breed.id} can be won with tactics alone: $bare", bare >= 15)
            assertTrue("${breed.id} is fair with good things: $clever", clever >= 75)
            for (n in 2..4) assertTrue("${breed.id} is fair for $n", rate(breed, ready, n, ::clever) >= 70)
            if (breed.trips > 0 || breed.ties || breed.soft < 100 || breed.feeds > 0 || breed.chips > 0 || breed.fades) assertTrue("${breed.id} has a trick: $clever and $careful", clever - careful >= 15)
        }
        assertEquals("", problems.joinToString("\n"))
    }

    @Test
    fun `what enemies can do really happens`() {
        val seen = mutableSetOf<String>()
        for (breed in Breed.all.values) repeat(300) { n ->
            var s = Fight.start(n * 31L, List(1 + n % 3) { Loadout(health = 90) }, breed)
            var raged = 0
            while (!s.over) {
                (s.intent as? Intent.Heavy)?.let { h ->
                    assertEquals(breed.denies, h.not != null)
                    assertNotEquals("a call never contradicts itself", h.direction, h.not)
                    if (h.notFirst) seen += "notFirst"
                }
                val result = Fight.resolve(s, s.activeSeats.associateWith { seat -> if (n % 2 == 0) Choice.GUARD else clever(s, seat) })
                result.events.forEach { e ->
                    when (e) {
                        is FightEvent.Tripped -> { seen += "tripped"; assertTrue(breed.trips > 0 && result.state.enemy.hp > 0) }
                        is FightEvent.Tied -> { seen += "tied"; assertTrue(breed.ties && (result.state.over || result.state.fighters[e.seat].tied)) }
                        is FightEvent.Enraged -> { seen += "enraged"; raged++; assertTrue(breed.rages) }
                        else -> Unit
                    }
                }
                s = result.state
            }
            assertTrue(raged <= 1 && s.round <= breed.rounds)
        }
        assertEquals(setOf("notFirst", "tripped", "tied", "enraged"), seen)
    }

    @Test
    fun `tied arms hardly hit until they are torn free`() {
        val s = Fight.start(4, listOf(Loadout(critical = 0)), Breed.SPIDER).copy(intent = Intent.Harden)
        val tied = s.copy(fighters = listOf(s.fighters[0].copy(tied = true)))
        fun hit(state: FightState) = Fight.resolve(state, mapOf(0 to Choice.ATTACK)).let { r -> (r.events.first { it is FightEvent.Hit } as FightEvent.Hit).damage to r.state.fighters[0].tied }
        assertEquals(hit(s).first / 3, hit(tied).first)
        assertEquals(true, hit(tied).second)
        assertEquals(false, Fight.resolve(tied, mapOf(0 to Choice.BREAK)).state.fighters[0].tied)
        assertNotEquals(s.checksum(), tied.checksum())
    }

    private companion object {
        const val KNOWN = "WON 10 73cd0d642803b0c7"
    }
}
