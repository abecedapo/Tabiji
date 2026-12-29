package io.github.abecedapo.tabiji.rules

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/** Boar fights that were recorded with version 0.5.0. As long as they are equal, both versions can fight together. */
class OldFightsTest {
    private fun fights(): String = (0 until 400).joinToString("\n") { n ->
        val r = Random(n * 13L)
        val party = List(1 + n % 4) { Loadout(56 + r.nextInt(40), 14 + r.nextInt(20), 14 + r.nextInt(30), r.nextInt(30), 100 + r.nextInt(40), 20 + r.nextInt(20), r.nextInt(4), 75 + 25 * r.nextInt(3)) }
        var s = Fight.start(n * 7919L, party)
        while (!s.over) s = Fight.resolve(s, s.activeSeats.associateWith { seat -> Fight.choicesFor(s, seat).let { it[r.nextInt(it.size)] } }).state
        "$n ${s.outcome} ${s.round} ${s.checksum()}"
    }

    @Test
    fun `the boar fights as it always did`() {
        assertEquals(javaClass.getResource("/boar-fights.txt")!!.readText(), fights())
    }
}
