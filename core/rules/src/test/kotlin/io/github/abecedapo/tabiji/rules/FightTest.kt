package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FightTest {
    private fun fights(breed: Breed, l: Loadout, knows: Int, party: Int = 1, n: Int = 1500) = (1..n).map { Learner(knows).play(Fight.start(it * 7919L, List(party) { l }, breed)) }
    private fun List<FightState>.won() = count { it.outcome == Outcome.WON } * 100 / size
    private fun List<FightState>.asked() = map { it.round }.average().toInt()

    private val first = Loadout()
    private val ready = Loadout(health = 78, attack = 28, defense = 28, critical = 12)
    private val own = Loadout(health = 98, attack = 37, defense = 42, critical = 14, healing = 34, potions = 2)
    private val good = Loadout(health = 104, attack = 38, defense = 55, critical = 12, healing = 34)
    private val forged = Loadout(health = 126, attack = 47, defense = 66, critical = 14, healing = 36, potions = 3, skills = Choice.JAPANESE.toSet())
    private val star = Loadout(health = 150, attack = 58, defense = 86, critical = 16, healing = 40, potions = 3, skills = Choice.JAPANESE.toSet())

    /** What somebody wears when they meet each enemy for the first time. */
    private val expected = mapOf(
        Breed.EXAM to Loadout(potions = 0),
        Breed.BOAR to first, Breed.WOLF to ready, Breed.SPIDER to ready, Breed.SLIME to ready, Breed.SALAMANDER to ready, Breed.BATS to ready, Breed.CRAB to ready, Breed.WISP to ready,
        Breed.GUARDIAN to own, Breed.KAPPA to good, Breed.UMBRELLA to good, Breed.EEL to forged, Breed.MASK to forged, Breed.SOLDIER to forged,
        Breed.OCTOPUS to forged, Breed.LION to forged, Breed.TENGU to forged, Breed.REGENT to star, Breed.ONI to star, Breed.DRAGON to star,
    )

    @Test
    fun `what somebody knows decides every fight`() {
        assertEquals("every enemy is checked", Breed.all.values.toSet(), expected.keys)
        val problems = mutableListOf<String>()
        fun check(say: String, fine: Boolean) { if (!fine) problems += say }
        for ((breed, l) in expected - Breed.EXAM) {
            val sure = fights(breed, l, 90)
            val (well, half, guess) = listOf(80, 60, 25).map { fights(breed, l, it).won() }
            val groups = (2..4).map { fights(breed, l, 80, it).won() }
            println("${breed.id}: knows 90 % ${sure.won()} %, 80 % $well %, 60 % $half %, guesses $guess %. Groups who know 80 %: $groups. ${sure.asked()} questions, for four ${fights(breed, l, 80, 4).asked()}")
            check("${breed.id} is fair: $well", well in 82..100 && sure.won() >= well)
            check("${breed.id} needs learning: $half", half in 20..85 && half < well)
            check("${breed.id} cannot be guessed: $guess", guess <= if (breed == Breed.BOAR) 25 else 8)
            check("${breed.id} is fair together: $groups", groups.all { it >= 75 })
            check("${breed.id} does not take forever: ${sure.asked()}", sure.asked() <= if (breed.next != null) 34 else if (breed.rounds > 16) 26 else 18)
        }
        assertEquals("", problems.joinToString("\n"))
    }

    @Test
    fun `a final exam is harder than everything else`() {
        val rates = listOf(95, 90, 85, 80, 70, 60).associateWith { fights(Breed.EXAM, expected.getValue(Breed.EXAM), it) }
        println("exam: " + rates.map { (k, r) -> "$k %: ${r.won()} % in ${r.asked()}" })
        assertTrue(rates.getValue(95).won() >= 85 && rates.getValue(90).won() in 60..85 && rates.getValue(80).won() in 10..40 && rates.getValue(70).won() <= 10)
        assertTrue(rates.getValue(90).asked() in 18..28)
    }

    @Test
    fun `same seed and answers give the same fight`() {
        fun play(seed: Long, party: Int, breed: Breed) = Random(seed).let { r ->
            var s = Fight.start(seed, List(party) { Loadout(traits = Trait.entries.filter { it.fights && r.nextInt(4) == 0 }.toSet(), skills = Choice.JAPANESE.toSet()) }, breed)
            while (!s.over) s = Fight.resolve(s, s.activeSeats.associateWith { Deed.entries[r.nextInt(6)] }).state
            s
        }
        Breed.all.values.forEach { b -> repeat(40) { n -> assertEquals(play(n.toLong(), 1 + n % 4, b).checksum(), play(n.toLong(), 1 + n % 4, b).checksum()) } }
    }

    @Test
    fun `a known fight never changes without a new rules version`() {
        val end = Learner(80).play(Fight.start(20261231L, 2))
        assertEquals("version 6", 6, RULES_VERSION)
        assertEquals(KNOWN, "${end.outcome} ${end.round} ${end.checksum()}")
    }

    @Test
    fun `turns alternate, and everything ends`() {
        for (breed in Breed.all.values) repeat(200) { n ->
            val r = Random(n.toLong())
            var s = Fight.start(n * 13L, List(1 + n % 4) { Loadout(health = 60 + r.nextInt(80)) }, breed)
            assertTrue("the fighters begin", s.yours && !s.small)
            while (!s.over) {
                assertTrue(s.activeSeats.isNotEmpty())
                (s.intent as? Intent.Strike)?.let { assertEquals(listOf(it.seat), s.activeSeats) }
                (s.intent as? Intent.Heavy)?.let { h -> assertEquals(breed.denies, h.not != null); assertNotEquals("a call never contradicts itself", h.direction, h.not) }
                val before = s
                val result = Fight.resolve(s, s.activeSeats.associateWith { Deed.entries[r.nextInt(6)] })
                s = result.state
                if (!before.yours && !s.over) assertTrue("after a blow it is their turn", s.yours && !s.small)
                val broken = result.events.any { it is FightEvent.StanceBroken || it is FightEvent.Bowed }
                if (before.yours && !s.over) assertEquals("a broken stance costs it the turn", !broken, !s.yours || s.small)
                assertTrue(result.events.filterIsInstance<FightEvent.Returned>().isEmpty() || s.enemy.hp > 0)
            }
            assertTrue(s.round <= breed.rounds * 2)
        }
    }

    @Test
    fun `an answer that does not fit counts as none`() {
        val s = Fight.start(8, 1)
        assertEquals(Fight.resolve(s, emptyMap()).state, Fight.resolve(s, mapOf(0 to Deed.BLOCK)).state)
        assertEquals("nothing to heal", Fight.resolve(s, emptyMap()).state, Fight.resolve(s, mapOf(0 to Deed.DRINK)).state)
        val two = Fight.start(3, 2).let { it.copy(fighters = listOf(it.fighters[0], it.fighters[1].copy(hp = 0))) }
        assertTrue("a fallen fighter does not hold up the round", Fight.isComplete(two, mapOf(0 to Deed.HIT)))
        Deed.entries.forEach { assertEquals(it, Deed.of(it.wire)); assertTrue(it.wire in listOf("ATTACK", "BREAK", "GUARD", "POTION", "BRACE_LEFT", "BRACE_RIGHT", "BRACE_ABOVE", "0", "1", "2", "3")) }
        assertEquals("the server fills in the careful one", Deed.GRAZE, Deed.of("GUARD"))
        assertEquals(Fight.resolve(Fight.start(5, 2), linkedMapOf(0 to Deed.HIT, 1 to Deed.MISS)), Fight.resolve(Fight.start(5, 2), linkedMapOf(1 to Deed.MISS, 0 to Deed.HIT)))
    }

    @Test
    fun `right answers in a row hit harder, and a wrong one starts over`() {
        val s = Fight.start(2, listOf(Loadout(critical = 0)), Breed.DRAGON)
        fun damage(streak: Int, act: Deed = Deed.HIT, l: Loadout = s.fighters[0].loadout) = Fight.resolve(s.copy(fighters = listOf(s.fighters[0].copy(streak = streak, loadout = l))), mapOf(0 to act)).let { r -> (r.events.first() as FightEvent.Hit).damage to r.state.fighters[0].streak }
        assertTrue(damage(5).first > damage(0).first)
        assertEquals(damage(5).first, damage(40).first)
        assertEquals(6, damage(5).second)
        assertEquals(0, damage(5, Deed.MISS).second)
        assertTrue(damage(5, Deed.MISS).first * 3 < damage(0).first)
        val words = s.fighters[0].loadout.copy(skills = setOf(Choice.WORD, Choice.SPELL))
        assertTrue("a word strike", damage(0, l = words).first >= damage(0).first)
        assertTrue("the fourth is a spell", damage(3, l = words).first > damage(4, l = words).first * 2)
        assertTrue("with a long breath the third", damage(2, l = words.copy(traits = setOf(Trait.BREATH))).first > damage(3, l = words.copy(traits = setOf(Trait.BREATH))).first * 2)
    }

    private fun blow(l: Loadout, breed: Breed = Breed.BOAR, intent: Intent = Intent.Strike(0)) = Fight.start(9, listOf(l), breed).copy(intent = intent)
    private fun FightState.answer(act: Deed) = Fight.resolve(this, mapOf(0 to act))

    @Test
    fun `a block in time takes almost everything`() {
        val s = blow(Loadout(health = 300))
        val (block, graze, open) = listOf(Deed.BLOCK, Deed.GRAZE, Deed.OPEN).map { 300 - s.answer(it).state.fighters[0].hp }
        assertTrue("$block $graze $open", block * 4 < open && graze in open * 4 / 10..open * 6 / 10)
        assertEquals("a shield of words takes all of it", 300, blow(Loadout(health = 300, skills = setOf(Choice.SHIELD))).answer(Deed.BLOCK).state.fighters[0].hp)
        assertTrue("a counter hits back", blow(Loadout(skills = setOf(Choice.COUNTER))).answer(Deed.BLOCK).state.enemy.hp < s.enemy.hp)
    }

    @Test
    fun `every enemy has its own way`() {
        val me = Loadout(health = 300, critical = 0)
        fun has(r: RoundResult, e: Class<out FightEvent>) = r.events.any { e.isInstance(it) }
        assertTrue(has(blow(me, Breed.WOLF).answer(Deed.BLOCK), FightEvent.Returned::class.java))
        val tied = blow(me, Breed.SPIDER).answer(Deed.OPEN).state
        assertTrue(tied.fighters[0].tied && !blow(me, Breed.SPIDER).answer(Deed.GRAZE).state.fighters[0].tied)
        assertTrue(tied.answer(Deed.MISS).state.fighters[0].tied && !tied.answer(Deed.HIT).state.fighters[0].tied)
        assertEquals(1, blow(me, Breed.BATS).answer(Deed.BLOCK).state.enemy.openRounds)
        assertTrue(has(blow(me, Breed.BATS).let { it.copy(enemy = it.enemy.copy(hp = 20)) }.answer(Deed.OPEN), FightEvent.Fed::class.java))
        assertTrue(blow(me, Breed.CRAB, Intent.Yours()).answer(Deed.HIT).state.enemy.defense < Breed.CRAB.defense)
        val kappa = blow(me, Breed.KAPPA, Intent.Yours(small = true)).let { it.copy(enemy = it.enemy.copy(hp = 50)) }
        assertTrue(has(kappa.answer(Deed.HIT), FightEvent.Bowed::class.java) && has(kappa.answer(Deed.MISS), FightEvent.Mended::class.java))
        val eel = blow(me, Breed.EEL, Intent.Yours(small = true))
        assertTrue(has(eel.answer(Deed.MISS), FightEvent.Shocked::class.java) && !has(eel.answer(Deed.HIT), FightEvent.Shocked::class.java))
        assertTrue("a shock alone fells nobody", eel.copy(fighters = listOf(eel.fighters[0].copy(hp = 3))).answer(Deed.MISS).state.fighters[0].standing)
        assertEquals(1, blow(me, Breed.TENGU, Intent.Heavy(Direction.LEFT, 0, Direction.ABOVE)).answer(Deed.BLOCK).state.enemy.openRounds)
        fun hit(b: Breed, turns: Int) = (blow(me, b, Intent.Yours()).copy(turns = turns).answer(Deed.HIT).events.first() as FightEvent.Hit).damage
        assertTrue("half of it is mist", hit(Breed.WISP, 1) * 2 <= hit(Breed.WISP, 0) + 1)
        assertTrue("an open umbrella", hit(Breed.UMBRELLA, 0) < hit(Breed.UMBRELLA, 1))
    }

    @Test
    fun `every trait does what it says`() {
        val plain = Loadout(health = 66, attack = 24, defense = 24)
        fun rate(l: Loadout) = fights(Breed.CRAB, l, 70, n = 3000).count { it.outcome == Outcome.WON } / 30.0
        val bare = rate(plain)
        val with = Trait.entries.filter { it.fights }.associateWith { t -> rate(plain.copy(traits = setOf(t), skills = if (t == Trait.BREATH) setOf(Choice.SPELL) else emptySet())) - if (t == Trait.BREATH) rate(plain.copy(skills = setOf(Choice.SPELL))) - bare else 0.0 }
        println("crab without a trait $bare %, with one: $with")
        assertTrue("$with", with.all { (t, r) -> r > bare - if (t == Trait.RECKLESS || t == Trait.BITTER) 1 else 0 })
        val s = blow(plain.copy(traits = setOf(Trait.SECOND)), Breed.WOLF, Intent.Sweep).let { it.copy(fighters = listOf(it.fighters[0].copy(hp = 2))) }
        val saved = s.answer(Deed.OPEN).state
        assertEquals(1, saved.fighters[0].hp)
        assertFalse("only once", saved.copy(intent = Intent.Sweep).answer(Deed.OPEN).state.fighters[0].standing)
        assertTrue(blow(plain.copy(traits = setOf(Trait.TURN))).answer(Deed.BLOCK).state.fighters[0].poised)
    }

    @Test
    fun `strength, protection and difficulty change a fight, and nothing can break it`() {
        fun rate(l: Loadout) = fights(Breed.WOLF, l, 65).won()
        val plain = rate(first)
        assertTrue(rate(Loadout(attack = 28)) > plain && rate(Loadout(defense = 40, health = 80)) > plain)
        assertTrue(rate(Loadout(taken = 75)) > plain && rate(Loadout(taken = 125)) < plain)
        val broken = Fight.start(1, listOf(Loadout(-5, -5, -5, 900, -1, 0, 99, 0))).fighters[0]
        assertEquals(Loadout(1, 1, 0, 75, 10, 1, 5, 50), broken.loadout)
        assertEquals(5, broken.potions)
        val s = Fight.start(1, 2)
        assertNotEquals(s.checksum(), s.copy(fighters = listOf(s.fighters[0].copy(hp = 59), s.fighters[1])).checksum())
    }

    private companion object {
        const val KNOWN = "WON 8 2458b4c10ee563cf"
    }
}
