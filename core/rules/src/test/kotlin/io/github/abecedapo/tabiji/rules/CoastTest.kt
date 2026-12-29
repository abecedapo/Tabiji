package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The enemies between the coast and the crater, weapons with a name, and the kettle. */
class CoastTest {
    private fun play(seed: Long, breed: Breed, loadout: Loadout, party: Int = 1, pick: (FightState, Int) -> Choice): FightState {
        var s = Fight.start(seed, List(party) { loadout }, breed)
        while (!s.over) s = Fight.resolve(s, s.activeSeats.associateWith { pick(s, it) }).state
        return s
    }

    private fun rate(breed: Breed, loadout: Loadout, party: Int = 1, pick: (FightState, Int) -> Choice) = (1L..1000).count { play(it * 7919, breed, loadout, party, pick).outcome == Outcome.WON } / 10

    private fun aimed(s: FightState, seat: Int) = (s.intent as? Intent.Strike)?.seat == seat

    /** Reads the calls and pushes against hardened skin, but has never met any of these. */
    private fun plain(s: FightState, seat: Int): Choice = Fight.choicesFor(s, seat).let { can ->
        when {
            s.intent is Intent.Heavy -> Choice.entries.first { it.braces == (s.intent as Intent.Heavy).direction }
            Choice.POTION in can && s.fighters[seat].hp * 3 < s.fighters[seat].maxHp -> Choice.POTION
            s.intent == Intent.Seal -> Choice.GUARD
            else -> Choice.ATTACK
        }
    }

    private fun clever(s: FightState, seat: Int): Choice = Fight.choicesFor(s, seat).let { can ->
        val me = s.fighters[seat]
        when {
            s.intent is Intent.Heavy -> Choice.entries.first { it.braces == (s.intent as Intent.Heavy).direction }
            Choice.POTION in can && me.hp * 5 < me.maxHp * 2 -> Choice.POTION
            s.intent == Intent.Seal -> Choice.SHIELD
            s.breed.bows && s.intent == Intent.Harden && seat == s.activeSeats.first() -> Choice.GUARD
            s.intent == Intent.Harden -> Choice.BREAK
            me.tied -> Choice.BREAK
            aimed(s, seat) && s.enemy.openRounds == 0 && (s.breed.scatters || s.breed.trips > 0) -> Choice.GUARD
            aimed(s, seat) && s.breed.feeds > 0 && s.enemy.openRounds == 0 -> Choice.GUARD
            s.breed.chips > 0 && s.enemy.defense > 60 -> Choice.BREAK
            s.faded -> if (aimed(s, seat)) Choice.GUARD else Choice.BREAK
            else -> Choice.ATTACK
        }
    }

    /** The same, and with words. */
    private fun fluent(s: FightState, seat: Int): Choice = Fight.choicesFor(s, seat).let { can ->
        val c = clever(s, seat)
        when {
            c == Choice.POTION || s.intent is Intent.Heavy || s.intent == Intent.Seal || c == Choice.BREAK && s.fighters[seat].tied -> c
            Choice.SPELL in can -> Choice.SPELL
            Choice.COUNTER in can && c != Choice.BREAK -> Choice.COUNTER
            else -> c
        }
    }

    private val forged = Loadout(health = 126, attack = 47, defense = 66, critical = 14, healing = 36, potions = 3)
    private val star = Loadout(health = 150, attack = 58, defense = 86, critical = 16, healing = 40, potions = 3)
    private val named = Loadout(health = 178, attack = 66, defense = 98, critical = 20, healing = 48, potions = 4, traits = setOf(Trait.SECOND, Trait.CLEAR, Trait.PIERCE))
    private fun Loadout.speaks() = copy(skills = Choice.JAPANESE.toSet())

    /** Speaks, and is wrong every fourth time. */
    private fun learner(s: FightState, seat: Int): Choice = fluent(s, seat).let { if (it.cost > 0 && (s.randomState + seat).mod(4) == 0) it.plain else it }

    @Test
    fun `everybody out there is beaten by understanding them`() {
        for ((breed, own) in listOf(Breed.OCTOPUS to forged, Breed.LION to forged, Breed.TENGU to forged, Breed.ONI to star, Breed.DRAGON to star)) {
            val mash = rate(breed, own) { s, _ -> Fight.choicesFor(s, 0).first() }
            val (plain, clever, learner) = listOf(rate(breed, own, 1, ::plain), rate(breed, own, 1, ::clever), rate(breed, own.speaks(), 1, ::learner))
            val two = rate(breed, own.speaks(), 2, ::learner)
            val poor = rate(breed, forged.copy(health = 104, attack = 38, defense = 55).speaks(), 1, ::learner)
            println("${breed.id}: plain $plain %, clever $clever %, with words $learner %, two $two %, with older gear $poor %, mashing $mash %, rounds ${(1L..200).map { play(it, breed, own.speaks(), 1, ::learner).round }.average().toInt()}")
            assertTrue(breed.id, learner >= 80 && two >= 80 && mash < 15 && clever in 15..90 && clever + 20 >= plain && poor < learner)
        }
    }

    @Test
    fun `whoever touches a charged eel regrets it`() {
        val me = Loadout(attack = 10, health = 200, skills = Choice.JAPANESE.toSet(), focus = 4)
        val s = generateSequence(Fight.start(3, listOf(me), Breed.EEL)) { Fight.resolve(it, mapOf(0 to Choice.GUARD)).state }.first { it.intent == Intent.Harden }
        fun shock(c: Choice) = Fight.resolve(s, mapOf(0 to c)).events.filterIsInstance<FightEvent.Shocked>().sumOf { it.damage }
        assertTrue(shock(Choice.ATTACK) > 0 && shock(Choice.WORD) > 0)
        assertEquals(0, shock(Choice.BREAK) + shock(Choice.GUARD) + shock(Choice.SPELL))
        val weak = s.copy(fighters = listOf(s.fighters[0].copy(hp = 3)))
        assertTrue("a shock alone fells nobody", Fight.resolve(weak, mapOf(0 to Choice.ATTACK)).state.fighters[0].standing)
    }

    @Test
    fun `the wind carries a tengu away`() {
        val s = generateSequence(Fight.start(3, listOf(Loadout(health = 400, defense = 200)), Breed.TENGU)) { Fight.resolve(it, mapOf(0 to Choice.GUARD)).state }.first { it.intent is Intent.Heavy }
        val from = (s.intent as Intent.Heavy).direction
        val right = Fight.resolve(s, mapOf(0 to Choice.entries.first { it.braces == from }))
        assertTrue(FightEvent.Scattered(0) in right.events && right.state.enemy.openRounds == 1)
        assertEquals(0, Fight.resolve(s, mapOf(0 to Choice.entries.first { it.braces != null && it.braces != from })).state.enemy.openRounds)
    }

    @Test
    fun `a weapon with a name has its own rule`() {
        fun me(vararg t: Trait) = Loadout(health = 300, attack = 40, critical = 0, traits = t.toSet(), skills = Choice.JAPANESE.toSet(), focus = 1)
        fun hits(l: Loadout, round: Int, breed: Breed = Breed.BOAR): List<Int> {
            var s = Fight.start(11, listOf(l), breed)
            repeat(round - 1) { s = Fight.resolve(s, mapOf(0 to Choice.BREAK)).state }
            return Fight.resolve(s.copy(intent = Intent.Sweep), mapOf(0 to Choice.ATTACK)).events.filterIsInstance<FightEvent.Hit>().map { it.damage }
        }
        assertEquals(listOf(1, 1, 2), (1..3).map { hits(me(Trait.ECHO), it).size })
        assertTrue(hits(me(Trait.PIERCE), 1, Breed.LION).single() > hits(me(), 1, Breed.LION).single() * 3)
        assertEquals(listOf(4, 3, 2, 0), listOf(me().cost(Choice.SPELL), me(Trait.BREATH).cost(Choice.SPELL), me(Trait.BREATH).cost(Choice.WORD), me(Trait.BREATH).cost(Choice.ATTACK)))
        fun can(l: Loadout) = Choice.SPELL in Fight.choicesFor(Fight.start(2, listOf(l.copy(focus = 3))), 0)
        assertTrue(can(me(Trait.BREATH)) && !can(me()))
        val s = Fight.start(2, listOf(me(Trait.TURN)))
        val guarded = Fight.resolve(s, mapOf(0 to Choice.GUARD)).state
        assertTrue(guarded.fighters[0].poised)
        assertFalse(Fight.resolve(guarded.copy(intent = Intent.Sweep), mapOf(0 to Choice.ATTACK)).state.fighters[0].poised)
        val bare = rate(Breed.DRAGON, forged.speaks(), 1, ::learner)
        val with = listOf(Trait.ECHO, Trait.PIERCE, Trait.BREATH, Trait.TURN).associateWith { rate(Breed.DRAGON, forged.copy(traits = setOf(it)).speaks(), 1, ::learner) }
        println("the dragon without a name $bare %, with one: $with")
        assertTrue(with.values.all { it >= bare + 3 })
    }

    // ---- The kettle

    @Test
    fun `a scroll has one answer for everything`() {
        val seen = mutableSetOf<Any>()
        repeat(2000) { n ->
            var b = Brewing.open(n * 31L)
            assertEquals(b, Brewing.open(n * 31L))
            assertEquals("every ladle once", Ladle.entries.toSet(), b.lines.map { it.act }.toSet())
            assertEquals(2, b.sights.count { it.quiet })
            assertFalse("it never begins with silence", b.sights.first().quiet)
            assertTrue(b.sights.zipWithNext().all { (x, y) -> x.hue != y.hue })
            while (!b.over) { seen += b.now!!; b = b.copy(acts = b.acts + b.right(b.now!!)) }
            assertEquals(Brewing.TURNS, b.good)
            assertEquals(Quality.MASTER, Brewing.quality(b, 1, 1, false))
            assertEquals("help costs the very best", Quality.FINE, Brewing.quality(b, 9, 1, true))
            val slip = b.copy(acts = b.acts.dropLast(1) + Ladle.entries.first { it != b.acts.last() })
            assertEquals(Quality.FINE, Brewing.quality(slip, 1, 1, false))
            assertEquals("a good hand saves it", Quality.MASTER, Brewing.quality(slip, 6, 1, false))
        }
        assertEquals(8, seen.size)
        val same = (1..3000).map { n -> Brewing.open(n * 13L).let { b -> b.copy(acts = List(Brewing.TURNS) { Ladle.STIR }) } }
        assertTrue("always the same is no plan", same.count { Brewing.quality(it, 1, 1, false) >= Quality.FINE } < 30)
    }

    // ---- The sunken halls

    private val smith = Locksmith { random, _, reader, hands, _ ->
        val right = random.below(3)
        Lock(reader, hands, "$right", "", List(3) { Stone("bird", "red", it == 1) }, right)
    }
    private val halls = Delve(smith)

    private fun walk(id: String, seed: Long, party: List<Loadout>, fight: (FightState, Int) -> Choice): DelveState {
        var s = halls.start(id, seed, party, party.map { emptySet() })
        while (!s.over) {
            assertTrue("$id ends", s.turn < 260)
            val moves = s.seats.associateWith { seat ->
                val me = s.party[seat]
                when {
                    s.fight != null -> fight(s.fight!!, seat).wire
                    s.lock != null -> "${s.lock!!.right}"
                    s.doors.isNotEmpty() -> "${s.doors.indices.minBy { i -> listOf(Chamber.LOCK, Chamber.TRAP, Chamber.VEIN, Chamber.HOARD, Chamber.FIGHT).indexOf(s.doors[i].chamber) }}"
                    s.here!!.chamber == Chamber.TRAP -> "${Trap.valueOf(s.here!!.what).right}"
                    s.here!!.chamber == Chamber.HOARD -> if (me.hp > me.loadout.health * 2 / 3) "1" else "0"
                    s.here!!.chamber == Chamber.VEIN -> if (s.digs < 2) "0" else "1"
                    else -> if (me.hp > me.loadout.health * 3 / 4) "1" else "0"
                }
            }
            s = halls.resolve(s, moves).state
        }
        return s
    }

    @Test
    fun `the sunken halls are fair for one and for two`() {
        fun rate(id: String, l: Loadout, size: Int, fight: (FightState, Int) -> Choice) = (1..300).map { walk(id, it * 101L, List(size) { l }, fight) }.count { it.end == DelveEnd.CLEARED } / 3
        val lines = listOf("flood", "throne", "throne.1", "throne.3", "throne.5").associateWith { id ->
            listOf(rate(id, forged, 1, ::plain), rate(id, forged.speaks(), 1, ::learner), rate(id, forged.speaks(), 2, ::learner), rate(id, star.speaks(), 1, ::learner), rate(id, star.speaks(), 2, ::learner), rate(id, named.speaks(), 1, ::learner), rate(id, named.speaks(), 4, ::learner))
        }
        lines.forEach { (id, l) -> println("$id: without words ${l[0]} %, with words ${l[1]} %, two ${l[2]} %, star iron ${l[3]} %, two ${l[4]} %, with a name ${l[5]} %, four ${l[6]} %") }
        assertTrue("the outer halls", lines.getValue("flood").let { it[1] >= 90 && it[2] >= 90 })
        assertTrue("the first time below", lines.getValue("throne").let { it[1] >= 60 && it[2] >= 70 && it[0] <= 20 })
        assertTrue("it gets harder", lines.getValue("throne.5").let { it[3] <= 20 && it[5] >= 50 })
        repeat(200) { n -> assertEquals(walk("throne.2", n * 7L, List(1 + n % 3) { forged }, ::clever).checksum(), walk("throne.2", n * 7L, List(1 + n % 3) { forged }, ::clever).checksum()) }
        val met = (1..200).flatMap { n -> var s = halls.start("throne", n * 3L, listOf(named), listOf(emptySet())); buildList { while (!s.over) { s.here?.let { add(it.what) }; s = halls.resolve(s, s.seats.associateWith { if (s.fight != null) clever(s.fight!!, it).wire else "0" }).state } } }.toSet()
        assertTrue("$met", met.containsAll(Delve.HALLS.enemies + "regent" + Delve.HALLS.traps.map { it.name }) && met.none { it in Delve.MINE.enemies })
    }
}
