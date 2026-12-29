package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/*
 * A pot over a fire. Every dish wants its own heat, and in each turn something happens that the cook
 * knows beforehand: the fish goes in, the lid comes off. The hand on the fire has to be faster than the pot.
 */

/** What happens to the pot in one turn, and by how much its heat moves. */
@Serializable
enum class Stir(val change: Int, val text: String) {
    COLD(-26, "Something cold goes in"),
    WATER(-18, "Water goes in"),
    SIMMER(0, "It cooks by itself"),
    LID(12, "The lid goes on"),
    FAT(20, "Fat drips into the fire"),
    WIND(-10, "Wind blows through the coals"),
}

enum class Fire(val change: Int) { MORE(18), SAME(0), LESS(-18) }

data class Pot(
    /** Between these two everything is right. */
    val low: Int, val high: Int,
    val stirs: List<Stir>, val random: Long, val calm: Int,
    val heat: Int = 42, val turn: Int = 0,
    /** For every turn so far: 0 is right, below that it was too cold, above that too hot. */
    val past: List<Int> = emptyList(),
) {
    val over: Boolean get() = turn >= stirs.size
    val now: Stir? get() = stirs.getOrNull(turn)
    val next: Stir? get() = stirs.getOrNull(turn + 1)
    val good: Int get() = past.count { it == 0 }
}

object Cooking {
    const val TURNS = 5

    /** [level] is the skill, [hard] the level that the dish asks for. */
    fun light(seed: Long, low: Int, high: Int, stirs: List<Stir>, level: Int, hard: Int): Pot {
        val ease = ((level - hard) / 2).coerceIn(-2, 5)
        return Pot(low - ease, high + ease, stirs, seed, calm = (6 - (level - hard)).coerceIn(1, 7))
    }

    fun turn(p: Pot, fire: Fire): Pot {
        check(!p.over)
        val random = SeededRandom(p.random)
        val heat = (p.heat + fire.change + p.stirs[p.turn].change + random.between(-p.calm, p.calm)).coerceIn(0, 100)
        val off = if (heat < p.low) heat - p.low else if (heat > p.high) heat - p.high else 0
        return p.copy(heat = heat, turn = p.turn + 1, past = p.past + off, random = random.state)
    }

    fun quality(p: Pot, best: Quality): Quality = minOf(
        when (p.good) { 5 -> Quality.MASTER; 4 -> Quality.FINE; 3, 2 -> Quality.NORMAL; else -> Quality.POOR }, best,
    )

    /** A cook who thinks one turn ahead. For tests, and for the hint. */
    fun best(p: Pot): Fire = Fire.entries.minBy { f ->
        val heat = (p.heat + f.change + p.stirs[p.turn].change).coerceIn(0, 100)
        val middle = (p.low + p.high) / 2
        val off = if (heat < p.low) p.low - heat else if (heat > p.high) heat - p.high else 0
        val later = p.next?.let { n -> Fire.entries.minOf { g -> kotlin.math.abs(heat + g.change + n.change - middle) } } ?: 0
        off * 10 + later + kotlin.math.abs(heat - middle) / 3
    }
}
