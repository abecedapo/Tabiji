package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValleyTest {
    private fun play(seed: Long, breed: Breed, loadout: Loadout, party: Int = 1, pick: (FightState, Int) -> Choice): FightState {
        var s = Fight.start(seed, List(party) { loadout }, breed)
        while (!s.over) s = Fight.resolve(s, s.activeSeats.associateWith { pick(s, it) }).state
        return s
    }

    private fun rate(breed: Breed, loadout: Loadout, party: Int = 1, pick: (FightState, Int) -> Choice) = (1L..1500).count { play(it * 7919, breed, loadout, party, pick).outcome == Outcome.WON } / 15

    /** Knows what every enemy does, but not how these two are beaten. */
    private fun plain(s: FightState, seat: Int): Choice = when {
        s.intent is Intent.Heavy -> Choice.entries.first { it.braces == (s.intent as Intent.Heavy).direction }
        Choice.POTION in Fight.choicesFor(s, seat) && s.fighters[seat].hp * 3 < s.fighters[seat].maxHp -> Choice.POTION
        s.intent == Intent.Harden -> Choice.BREAK
        else -> Choice.ATTACK
    }

    private fun clever(s: FightState, seat: Int): Choice = when {
        s.breed.bows && s.intent == Intent.Harden -> if (seat == s.activeSeats.first()) Choice.GUARD else Choice.ATTACK
        s.unfolded && s.intent !is Intent.Heavy && Choice.POTION !in Fight.choicesFor(s, seat) -> Choice.BREAK
        else -> plain(s, seat)
    }

    @Test
    fun `the two in the valley reward manners and patience`() {
        val good = Loadout(health = 104, attack = 38, defense = 55, critical = 12, healing = 34)
        for (breed in listOf(Breed.KAPPA, Breed.UMBRELLA)) {
            val rates = listOf(rate(breed, good, 1, ::plain), rate(breed, good, 1, ::clever), rate(breed, good, 2, ::clever), rate(breed, Loadout(), 1, ::clever), rate(breed, good) { s, _ -> Fight.choicesFor(s, 0).first() })
            println("${breed.id}: plain ${rates[0]} %, clever ${rates[1]} %, two clever ${rates[2]} %, clever with first things ${rates[3]} %, mashing ${rates[4]} %")
            assertTrue(rates[1] in 85..100 && rates[1] >= rates[0] + 15 && rates[2] in 80..100 && rates[4] < 45)
        }
    }

    @Test
    fun `a bow is answered with a bow`() {
        val s = generateSequence(1L) { it + 1 }.map { Fight.start(it, listOf(Loadout(health = 400, attack = 5)), Breed.KAPPA) }
            .firstNotNullOf { first -> generateSequence(first) { if (it.over) null else Fight.resolve(it, mapOf(0 to Choice.ATTACK)).state }.firstOrNull { it.intent == Intent.Harden && !it.over } }
        val r = Fight.resolve(s, mapOf(0 to Choice.GUARD))
        assertTrue(FightEvent.Bowed(0) in r.events && FightEvent.EnemyStunned in r.events)
        assertEquals("it stays open for one more round", 1, r.state.enemy.openRounds)
        assertFalse(Fight.resolve(s, mapOf(0 to Choice.ATTACK)).events.any { it is FightEvent.Bowed })
    }

    @Test
    fun `an open umbrella lets only a spell through`() {
        val me = Loadout(attack = 40, skills = Choice.JAPANESE.toSet(), focus = 4)
        val s = Fight.start(5, listOf(me), Breed.UMBRELLA)
        assertTrue(s.unfolded)
        val hit = Fight.resolve(s, mapOf(0 to Choice.ATTACK)).events.filterIsInstance<FightEvent.Hit>().single()
        val spell = Fight.resolve(s, mapOf(0 to Choice.SPELL)).events.filterIsInstance<FightEvent.Hit>().single()
        assertTrue("$hit $spell", spell.damage > hit.damage * 4)
        assertFalse(Fight.resolve(s, mapOf(0 to Choice.GUARD)).state.unfolded)
    }

    @Test
    fun `patience wins an animal, and it remembers`() {
        fun tries(liked: Boolean, knows: Int): Double = (1L..2000).map { seed ->
            var memory = 0
            var n = 0
            val r = SeededRandom(seed)
            do {
                n++
                var t = Taming.start(seed * 31 + n, memory, liked)
                while (!t.over) t = t.answer(if (r.below(100) < knows) t.mood!!.right else Patience.entries[r.below(3)])
                memory = t.memory
            } while (!t.won && n < 60)
            n
        }.average()
        val table = listOf(100, 70, 0).associateWith { k -> tries(true, k) to tries(false, k) }
        println("tries until it comes along: $table")
        assertTrue("whoever looks closely needs one or two meetings", table.getValue(100).first <= 1.2 && table.getValue(100).second <= 2.0)
        assertTrue("whoever guesses needs many", table.getValue(0).first > 4 * table.getValue(100).first)
        val t = Taming.start(1, 0, true)
        assertTrue(Taming.start(1, 40, true).trust > t.trust)
        (1L..300).map { Taming.start(it, 0, false) }.forEach { s -> assertTrue(s.moods.windowed(3).none { it.distinct().size == 1 }) }
    }

    @Test
    fun `animals grow up slowly`() {
        assertEquals(1, Raising.level(0))
        (1 until Raising.MAX).forEach { assertTrue(Raising.start(it + 1) > Raising.start(it)); assertEquals(it, Raising.level(Raising.start(it + 1) - 1)) }
        println("work to level 5, 10 and 20: ${Raising.CHOICES.map(Raising::start)}")
    }
}
