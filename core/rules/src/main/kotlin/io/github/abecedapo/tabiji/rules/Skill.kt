package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/** What the hands learn. A skill grows only through its own work and has nothing to do with the level of the hero. */
@Serializable
enum class Skill(val title: String) {
    FISHING("Fishing"), GATHERING("Gathering"), CRAFTING("Crafting"), MINING("Mining"), COOKING("Cooking"), TRACKING("Tracking"), BREWING("Brewing");

    companion object {
        const val MAX = 20

        /** Work behind a level: 0, 40, 100, 180, 280 and so on. */
        fun start(level: Int): Int = 10 * (level - 1) * (level + 2)
        fun level(work: Int): Int = (MAX downTo 1).first { work >= start(it) }

        /** Work inside the current level, and how much the level needs. */
        fun progress(work: Int): Pair<Int, Int> = level(work).let { l -> if (l == MAX) 1 to 1 else work - start(l) to start(l + 1) - start(l) }
    }
}

/** How well something was made. [percent] applies to everything the thing does. */
@Serializable
enum class Quality(val title: String, val percent: Int) {
    POOR("Poor", 75), NORMAL("Normal", 100), FINE("Fine", 125), MASTER("Master", 150)
}

/**
 * Working on something: each stage is done with a steady or a bold hand. Steady always works, bold is
 * worth twice as much or leaves a flaw. The material decides how good it can get, the hand how good it becomes.
 */
object Bench {
    const val STAGES = 3

    /** Chance in percent that a bold hand succeeds. [hard] is the level that the recipe asks for. */
    fun chance(skill: Int, hard: Int): Int = (45 + 6 * (skill - hard)).coerceIn(25, 90)

    /** What experience adds before the first cut. */
    fun head(skill: Int, hard: Int): Int = ((skill - hard) / 3).coerceIn(0, 2)

    fun quality(score: Int, ceiling: Quality): Quality = minOf(
        when { score <= 1 -> Quality.POOR; score <= 3 -> Quality.NORMAL; score <= 5 -> Quality.FINE; else -> Quality.MASTER }, ceiling,
    )
}
