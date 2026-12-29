package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** Mining, cooking, tracking and the way through the old mine. */
class DepthTest {
    // ---- Mining

    private val worth = mapOf("stone" to 2, "copper" to 10, "iron" to 16, "gem" to 45)
    private val lodes = listOf(Lode(null, 6), Lode("stone", 5), Lode("copper", 5), Lode("iron", 5, 3), Lode("gem", 2, 5))

    private fun dig(seed: Long, rock: Rock, wood: Int = 0, ready: (Shaft) -> Boolean): Pair<Int, Shaft> {
        var s = Digging.open(seed, rock, lodes, 1)
        var props = 0
        while (!s.over) s = when {
            ready(s) -> Digging.leave(s)
            props < wood && s.firm <= s.worst + 6 -> { props++; Digging.stroke(s, Stroke.PROP) }
            else -> Digging.stroke(s, Stroke.SWING)
        }
        return s.found.sumOf { worth.getValue(it) } to s
    }

    @Test
    fun `stopping in time pays, and so does wood`() {
        for (rock in Rock.entries) {
            fun mean(wood: Int = 0, ready: (Shaft) -> Boolean) = (1..4000).sumOf { dig(it * 31L, rock, wood, ready).first } / 40
            val wise = mean { it.firm <= it.worst - 4 }
            val greedy = mean { false }
            val shy = mean { it.depth >= 2 }
            val propped = mean(2) { it.firm <= it.worst - 4 }
            println("$rock: stops in time $wise, never stops $greedy, stops at once $shy, with two props $propped")
            assertTrue("$rock", wise > shy * 5 / 4 && propped > wise * 11 / 10)
            if (rock != Rock.GRANITE) assertTrue("$rock greedy", wise > greedy * 11 / 10)
        }
        repeat(500) { n -> assertTrue(dig(n * 7L, Rock.EARTH) { it.firm <= it.worst }.second.end != DigEnd.BURIED) }
        val s = Digging.stroke(Digging.open(5, Rock.SLATE, lodes, 1, ear = true), Stroke.TAP)
        assertEquals("the first tap is free", Digging.LIGHT, s.light)
        assertEquals(s.layers.take(3), s.ahead)
        assertEquals(s.layers.drop(1).take(2), Digging.stroke(s, Stroke.SWING).ahead)
    }

    // ---- Cooking

    @Test
    fun `whoever thinks ahead cooks well`() {
        val dice = Random(1)
        val dishes = List(40) { List(Cooking.TURNS) { Stir.entries[dice.nextInt(Stir.entries.size)] } }
        fun mean(level: Int, pick: (Pot) -> Fire) = (1..3000).sumOf { n ->
            var p = Cooking.light(n * 17L, 48, 68, dishes[n % dishes.size], level, 1)
            while (!p.over) p = Cooking.turn(p, pick(p))
            p.good
        } / 30
        val r = Random(3)
        val best = mean(1, Cooking::best)
        val lazy = mean(1) { Fire.SAME }
        val blind = mean(1) { Fire.entries[r.nextInt(3)] }
        // Looks only at the heat and not at what comes next.
        val slow = mean(1) { p -> if (p.heat < p.low) Fire.MORE else if (p.heat > p.high) Fire.LESS else Fire.SAME }
        println("of 500 turns right: ahead $best, reacting $slow, lazy $lazy, blind $blind, at level 8 ${mean(8, Cooking::best)}")
        assertTrue(best > slow + 60 && slow > blind && best > 350)
    }

    // ---- Tracking

    private val beasts = listOf(Beast("hare", 60, 140, 80, 5), Beast("pheasant", 20, 90, 150, 5), Beast("deer", 150, 100, 70, 6))

    @Test
    fun `wind and ground decide a hunt`() {
        for (b in beasts) {
            fun rate(skill: Int, aim: Int, pick: (Stalk) -> Move): List<Int> {
                val ends = (1..3000).map { n ->
                    var s = Tracking.start(n * 13L, b, skill, aim, false)
                    while (!s.over) s = Tracking.move(s, pick(s))
                    s
                }
                return Shot.entries.take(3).map { shot -> ends.count { it.shot == shot && it.end == StalkEnd.SHOT } / 30 }
            }
            val wise = rate(1, 10, Tracking::best)
            val hasty = rate(1, 10) { if (it.distance <= 2) Move.SHOOT else Move.STEP }
            val expert = rate(8, 20, Tracking::best)
            println("${b.id}: thinking $wise, only walking $hasty, expert $expert")
            assertTrue("${b.id}", wise[0] >= hasty[0] + 15 && wise.sum() >= 60 && expert[0] > wise[0])
        }
    }

    // ---- The old mine

    /** Locks without language: the right stone is always the one that the clue names. */
    private val smith = Locksmith { random, _, reader, hands, _ ->
        val right = random.below(3)
        Lock(reader, hands, "$right", "", List(3) { Stone("bird", "red", it == 1) }, right)
    }
    private val mine = Delve(smith)
    private val own = Loadout(health = 98, attack = 37, defense = 42, critical = 14, healing = 34, potions = 2)

    private fun fighter(s: FightState, seat: Int): Choice {
        val me = s.fighters[seat]
        val can = Fight.choicesFor(s, seat)
        val aimed = s.intent is Intent.Strike && (s.intent as Intent.Strike).seat == seat
        return when {
            s.intent is Intent.Heavy -> Choice.entries.first { it.braces == (s.intent as Intent.Heavy).direction }
            Choice.POTION in can && me.hp <= me.maxHp * 2 / 5 -> Choice.POTION
            s.intent == Intent.Seal -> Choice.SHIELD
            Choice.SPELL in can && !s.faded -> Choice.SPELL
            Choice.COUNTER in can -> Choice.COUNTER
            s.intent == Intent.Harden -> Choice.BREAK
            s.breed.scatters && aimed && s.enemy.openRounds == 0 -> Choice.GUARD
            s.breed.chips > 0 && s.enemy.defense > 40 -> Choice.BREAK
            s.faded -> Choice.BREAK
            else -> Choice.ATTACK
        }
    }

    private fun walk(id: String, seed: Long, party: List<Loadout>, clever: Boolean = true): DelveState {
        var s = mine.start(id, seed, party, party.map { emptySet() })
        val r = Random(seed)
        while (!s.over) {
            assertTrue("$id ends, turn ${s.turn}", s.turn < 200)
            assertTrue(s.seats.isNotEmpty())
            val moves = s.seats.associateWith { seat ->
                val me = s.party[seat]
                when {
                    s.fight != null -> if (clever) fighter(s.fight!!, seat).wire else Fight.choicesFor(s.fight!!, seat).let { it[r.nextInt(it.size)] }.wire
                    !clever -> "${r.nextInt(3)}"
                    s.lock != null -> "${s.lock!!.right}"
                    s.doors.isNotEmpty() -> "${s.doors.indices.minBy { i -> listOf(Chamber.LOCK, Chamber.TRAP, Chamber.VEIN, Chamber.HOARD, Chamber.FIGHT).indexOf(s.doors[i].chamber) }}"
                    s.here!!.chamber == Chamber.TRAP -> "${Trap.valueOf(s.here!!.what).right}"
                    s.here!!.chamber == Chamber.HOARD -> if (me.hp > me.loadout.health * 2 / 3) "1" else "0"
                    s.here!!.chamber == Chamber.VEIN -> if (s.digs < 2) "0" else "1"
                    else -> if (me.hp > me.loadout.health * 3 / 4) "1" else "0"
                }
            }
            s = mine.resolve(s, moves).state
        }
        return s
    }

    @Test
    fun `the way through the mine is fair for one and for two`() {
        fun rate(id: String, l: Loadout, size: Int, clever: Boolean = true) = (1..600).map { walk(id, it * 101L, List(size) { l }, clever) }
        val words = own.copy(skills = Choice.JAPANESE.toSet())
        val iron = own.copy(health = 112, attack = 43, defense = 52, traits = setOf(Trait.SECOND, Trait.CLEAR), skills = Choice.JAPANESE.toSet(), potions = 3)
        val lines = listOf("gallery", "deep", "deep.1", "deep.3", "deep.5").associateWith { id ->
            listOf(rate(id, own, 1), rate(id, words, 1), rate(id, iron, 1), rate(id, own, 2), rate(id, iron, 2), rate(id, iron, 4), rate(id, own, 1, false)).map { r -> r.count { it.end == DelveEnd.CLEARED } / 6 }
        }
        lines.forEach { (id, l) -> println("$id: own gear ${l[0]}%, with words ${l[1]}%, with iron ${l[2]}%, two ${l[3]}%, two with iron ${l[4]}%, four with iron ${l[5]}%, without thinking ${l[6]}%") }
        println("turns in the deep: ${rate("deep", own, 1).map { it.turn }.average().toInt()}, at most ${rate("deep.5", iron, 2).maxOf { it.turn }}")
        assertTrue("the gallery", lines.getValue("gallery").let { it[0] >= 80 && it[3] >= 80 && it[6] < it[0] })
        assertTrue("the first time below", lines.getValue("deep").let { it[0] in 40..85 && it[2] >= 85 && it[4] >= 85 && it[6] <= 15 })
        assertTrue("it gets harder", lines.getValue("deep.5")[2] < lines.getValue("deep.1")[2] && lines.getValue("deep.5")[2] >= 25)
    }

    @Test
    fun `two devices build the same mine, and everything in it happens`() {
        val seen = mutableSetOf<Any>()
        repeat(400) { n ->
            val id = Delve.id("deep", n % 6)
            assertEquals(walk(id, n * 7L, List(1 + n % 3) { own }, n % 2 == 0).checksum(), walk(id, n * 7L, List(1 + n % 3) { own }, n % 2 == 0).checksum())
            var s = mine.start(id, n * 7L, List(1 + n % 3) { own.copy(health = 400) }, List(1 + n % 3) { emptySet() })
            assertEquals(n % 6, s.twists.size)
            val r = Random(n.toLong())
            while (!s.over) {
                val t = mine.resolve(s, s.seats.associateWith { if (r.nextInt(8) == 0) "GUARD" else if (s.fight != null) fighter(s.fight!!, it).wire else "${r.nextInt(3)}" })
                s.here?.let { seen += it.chamber; if (it.chamber == Chamber.TRAP) seen += it.what }
                t.events.forEach { seen += it::class.simpleName!! }
                assertTrue("nobody dies outside of a fight", t.state.fight != null || t.state.end == DelveEnd.FELL || t.state.party.all { it.hp > 0 })
                s = t.state
            }
            s.end?.let { seen += it }
        }
        assertTrue("$seen", seen.containsAll(Chamber.entries) && seen.containsAll(Delve.MINE.traps.map { it.name }) && seen.containsAll(listOf("Entered", "Opened", "Passed", "Took", "Hurt", "Rested", "Sharpened", "Ended")))
        val out = mine.start("deep", 3, listOf(own), listOf(emptySet())).copy(fight = null, here = null, doors = listOf(Door(Chamber.VEIN)), loot = listOf(Found(0, Loot.GEM)))
        assertEquals("turning back keeps everything", listOf(Found(0, Loot.GEM)), mine.resolve(out, mapOf(0 to "3")).state.loot)
    }

    // ---- Words and traits in a fight

    @Test
    fun `japanese skills help, cost focus and never replace the rest`() {
        val all = own.copy(skills = Choice.JAPANESE.toSet())
        assertTrue(Choice.JAPANESE.none { it in Fight.choicesFor(Fight.start(1, listOf(own)), 0) })
        var s = Fight.start(4, listOf(all), Breed.WOLF)
        assertEquals("a strike to begin with", Intent.Strike(0), s.intent)
        assertEquals(1, s.fighters[0].focus)
        assertTrue("nothing without focus", Choice.WORD !in Fight.choicesFor(s, 0))
        s = Fight.resolve(s, mapOf(0 to Choice.GUARD)).state
        assertEquals(2, s.fighters[0].focus)
        val strike = s.copy(intent = Intent.Strike(0))
        assertTrue(Fight.choicesFor(strike, 0).containsAll(listOf(Choice.WORD, Choice.SHIELD, Choice.COUNTER)) && Choice.SPELL !in Fight.choicesFor(strike, 0))
        fun after(c: Choice) = Fight.resolve(strike, mapOf(0 to c)).state
        assertEquals("the shield takes everything", strike.fighters[0].hp, after(Choice.SHIELD).fighters[0].hp)
        assertTrue("words hit harder", after(Choice.WORD).enemy.hp < after(Choice.ATTACK).enemy.hp)
        assertTrue("a counter does both", after(Choice.COUNTER).let { it.enemy.hp < strike.enemy.hp && it.fighters[0].hp > after(Choice.ATTACK).fighters[0].hp })
        assertEquals(1, after(Choice.COUNTER).fighters[0].focus)
        val full = strike.copy(fighters = listOf(strike.fighters[0].copy(focus = 4)))
        assertTrue(Fight.resolve(full, mapOf(0 to Choice.SPELL)).state.enemy.hp < Fight.resolve(full, mapOf(0 to Choice.WORD)).state.enemy.hp)
        Choice.entries.forEach { assertEquals(it, Choice.of(it.wire)); assertTrue(it.wire in listOf("ATTACK", "BREAK", "GUARD", "POTION", "BRACE_LEFT", "BRACE_RIGHT", "BRACE_ABOVE", "0", "1", "2", "3")) }
    }

    @Test
    fun `every trait does what it says`() {
        fun rate(l: Loadout, breed: Breed = Breed.WISP) = (1..1500).count { n ->
            var s = Fight.start(n * 7919L, listOf(l), breed)
            while (!s.over) s = Fight.resolve(s, mapOf(0 to fighter(s, 0))).state
            s.outcome == Outcome.WON
        } / 15
        val plain = Loadout(health = 66, attack = 24, defense = 24)
        val bare = rate(plain)
        val with = Trait.entries.filter { it.fights }.associateWith { rate(plain.copy(traits = setOf(it), skills = if (it == Trait.CLEAR) Choice.JAPANESE.toSet() else emptySet())) }
        println("wisp without a trait $bare%, with one: $with")
        assertTrue(listOf(Trait.FIRST, Trait.SECOND, Trait.CLEAR).all { with.getValue(it) > bare })
        val s = Fight.start(9, listOf(plain.copy(traits = setOf(Trait.SECOND))), Breed.WOLF).let { it.copy(fighters = listOf(it.fighters[0].copy(hp = 2)), intent = Intent.Sweep) }
        val saved = Fight.resolve(s, mapOf(0 to Choice.ATTACK)).state
        assertEquals(1, saved.fighters[0].hp)
        assertEquals(0, Fight.resolve(saved.copy(intent = Intent.Sweep), mapOf(0 to Choice.ATTACK)).state.fighters[0].hp)
        val thorns = Fight.start(9, listOf(plain.copy(traits = setOf(Trait.THORNS)))).copy(intent = Intent.Strike(0))
        assertTrue(Fight.resolve(thorns, mapOf(0 to Choice.GUARD)).state.enemy.hp < thorns.enemy.hp)
        val shaker = Fight.start(9, listOf(plain.copy(traits = setOf(Trait.SHAKER))))
        assertEquals(shaker.enemy.stance - 6, Fight.resolve(shaker, mapOf(0 to Choice.ATTACK)).state.enemy.stance)
    }
}
