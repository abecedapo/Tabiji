package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The enemies between the coast and the crater, weapons with a name, and the kettle. */
class CoastTest {
    private val forged = Loadout(health = 126, attack = 47, defense = 66, critical = 14, healing = 36, potions = 3, skills = Choice.JAPANESE.toSet())
    private val star = Loadout(health = 150, attack = 58, defense = 86, critical = 16, healing = 40, potions = 3, skills = Choice.JAPANESE.toSet())
    private val named = Loadout(health = 178, attack = 66, defense = 98, critical = 20, healing = 48, potions = 4, traits = setOf(Trait.SECOND, Trait.CLEAR, Trait.PIERCE), skills = Choice.JAPANESE.toSet())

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

    private fun walk(id: String, seed: Long, party: List<Loadout>, knows: Int): DelveState {
        val dice = SeededRandom(seed)
        var s = halls.start(id, seed, party, party.map { emptySet() })
        while (!s.over) {
            assertTrue("$id ends", s.turn < 260)
            val moves = s.seats.associateWith { seat ->
                val me = s.party[seat]
                when {
                    s.fight != null -> Learner(knows).act(s.fight!!, seat, dice).wire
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
        fun rate(id: String, l: Loadout, size: Int, knows: Int = 80) = (1..300).map { walk(id, it * 101L, List(size) { l }, knows) }.count { it.end == DelveEnd.CLEARED } / 3
        val lines = listOf("flood", "throne", "throne.1", "throne.3", "throne.5").associateWith { id ->
            listOf(rate(id, forged, 1), rate(id, forged, 2), rate(id, star, 1), rate(id, star, 2), rate(id, named, 1), rate(id, named, 4), rate(id, star, 1, 50))
        }
        lines.forEach { (id, l) -> println("$id: ${l[0]} %, two ${l[1]} %, star iron ${l[2]} %, two ${l[3]} %, with a name ${l[4]} %, four ${l[5]} %, star iron and half of it known ${l[6]} %") }
        assertTrue("the outer halls", lines.getValue("flood").let { it[0] >= 75 && it[1] >= 90 })
        assertTrue("the first time below", lines.getValue("throne").let { it[0] >= 40 && it[1] >= 60 && it[2] >= 75 && it[6] <= 40 })
        assertTrue("it gets harder", lines.getValue("throne.5").let { it[2] <= 45 && it[4] >= 50 })
        repeat(200) { n -> assertEquals(walk("throne.2", n * 7L, List(1 + n % 3) { forged }, 70).checksum(), walk("throne.2", n * 7L, List(1 + n % 3) { forged }, 70).checksum()) }
        val met = (1..200).flatMap { n -> var s = halls.start("throne", n * 3L, listOf(named), listOf(emptySet())); buildList { while (!s.over) { s.here?.let { add(it.what) }; s = halls.resolve(s, s.seats.associateWith { if (s.fight != null) Learner(85).act(s.fight!!, it, SeededRandom(s.turn.toLong())).wire else "0" }).state } } }.toSet()
        assertTrue("$met", met.containsAll(Delve.HALLS.enemies + "regent" + Delve.HALLS.traps.map { it.name }) && met.none { it in Delve.MINE.enemies })
    }
}
