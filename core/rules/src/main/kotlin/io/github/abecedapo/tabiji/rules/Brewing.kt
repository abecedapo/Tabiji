package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/*
 * A kettle that changes its colour, and a scroll that says what to do then. The scroll is written anew
 * for every brew, so nobody can learn it by heart. This file only knows what is right. The sentences
 * are made in core/learn, because this module knows no language.
 */

/** What the brew looks like. */
enum class Hue(val title: String) { RED("red"), BLUE("blue"), WHITE("white"), BLACK("black") }

/** What a hand can do at a kettle. */
@Serializable
enum class Ladle(val title: String) { SALT("Add salt"), STIR("Stir"), WATER("Add water"), FIRE("Light the fire"), WAIT("Wait") }

/** One look into the kettle. A [quiet] brew has stopped bubbling, and that goes before every colour. */
data class Sight(val hue: Hue, val quiet: Boolean)

/** One line of the scroll: what to do at a colour, or, without one, when it is quiet. [form] is how the sentence is built, from 0 to 99. */
data class Verse(val hue: Hue?, val act: Ladle, val form: Int)

data class Brew(val lines: List<Verse>, val sights: List<Sight>, val acts: List<Ladle> = emptyList()) {
    val over: Boolean get() = acts.size >= sights.size
    val now: Sight? get() = sights.getOrNull(acts.size)
    /** For every turn so far, whether it was right. */
    val past: List<Boolean> get() = acts.mapIndexed { i, a -> a == right(sights[i]) }
    val good: Int get() = past.count { it }
    fun right(sight: Sight): Ladle = lines.first { if (sight.quiet) it.hue == null else it.hue == sight.hue }.act
}

object Brewing {
    const val TURNS = 6

    fun open(seed: Long): Brew {
        val random = SeededRandom(seed)
        fun <T> mixed(all: List<T>): List<T> = all.toMutableList().also { for (i in it.lastIndex downTo 1) { val j = random.below(i + 1); val x = it[i]; it[i] = it[j]; it[j] = x } }
        val acts = mixed(Ladle.entries)
        val hues = mixed(Hue.entries)
        val lines = listOf(Verse(null, acts[0], random.below(100))) + hues.mapIndexed { i, h -> Verse(h, acts[1 + i], random.below(100)) }
        // It is quiet twice, but never at the very beginning, and no colour comes twice in a row.
        val quiet = mixed((1 until TURNS).toList()).take(2)
        var last: Hue? = null
        val sights = List(TURNS) { i -> Sight(Hue.entries.filter { it != last }.let { it[random.below(it.size)] }.also { last = it }, i in quiet) }
        return Brew(lines, sights)
    }

    /** From a level well above what the brew asks for, the hand makes up for one mistake. Whoever had the scroll read out never gets to the very top. */
    fun quality(brew: Brew, level: Int, hard: Int, told: Boolean): Quality {
        val good = minOf(TURNS, brew.good + if (level - hard >= 4) 1 else 0)
        return minOf(when (TURNS - good) { 0 -> Quality.MASTER; 1 -> Quality.FINE; 2, 3 -> Quality.NORMAL; else -> Quality.POOR }, if (told) Quality.FINE else Quality.MASTER)
    }
}
