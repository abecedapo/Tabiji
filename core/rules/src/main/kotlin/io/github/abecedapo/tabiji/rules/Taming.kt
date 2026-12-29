package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/*
 * Winning over an animal. It shows what it thinks, and each sign wants another answer. Nobody can force it:
 * whoever is wrong too often sees it leave, but it remembers and comes back a little less shy.
 */

/** What the animal shows, and what is right then. */
@Serializable
enum class Mood(val right: Patience) {
    /** It comes closer by itself. Any movement would end that. */
    CURIOUS(Patience.STILL),
    /** It smells the food. */
    HUNGRY(Patience.OFFER),
    /** It feels watched. */
    AFRAID(Patience.AWAY),
}

enum class Patience { STILL, OFFER, AWAY }

data class Taming(
    val moods: List<Mood>, /** Which of its texts is shown for each turn. */ val signs: List<Int>, val liked: Boolean,
    /** From 0 to 100. At 100 it comes along, at 0 it leaves. */
    val trust: Int, val turn: Int = 0, val last: Boolean? = null,
) {
    val mood: Mood? get() = moods.getOrNull(turn).takeIf { !over }
    val won: Boolean get() = trust >= 100
    val over: Boolean get() = won || trust <= 0 || turn >= moods.size

    /** What it keeps in mind for the next time. */
    val memory: Int get() = if (won) 100 else maxOf(0, trust - 25) / 2

    fun answer(p: Patience): Taming {
        check(!over)
        val good = p == moods[turn].right
        val step = when {
            good -> if (p == Patience.OFFER && liked) 26 else 19
            moods[turn] == Mood.AFRAID -> -22
            else -> -13
        }
        return copy(trust = (trust + step).coerceIn(0, 100), turn = turn + 1, last = good)
    }

    companion object {
        const val TURNS = 6
        const val TEXTS = 3

        /** [memory] is what it remembers of the last time, [liked] whether the food is its favourite. */
        fun start(seed: Long, memory: Int, liked: Boolean): Taming {
            val random = SeededRandom(seed)
            val moods = mutableListOf<Mood>()
            // Never the same three times, so that nobody can only repeat an answer.
            while (moods.size < TURNS) Mood.entries[random.below(3)].let { m -> if (moods.takeLast(2).count { it == m } < 2) moods += m }
            return Taming(moods, List(TURNS) { random.below(TEXTS) }, liked, trust = minOf(60, 22 + memory + if (liked) 10 else 0))
        }
    }
}

/** What an animal is good at when it travels along. */
@Serializable
enum class Role(val title: String, val text: String) {
    TRACKER("Tracker", "Finds trails, and sees what you do not"),
    GUARD("Guard", "Stands between you and trouble"),
    GATHERER("Gatherer", "Knows where something grows"),
    FINDER("Finder", "Brings things that nobody has lost"),
    FISHER("Fisher", "Knows what the water thinks"),
}

/** Growing up. Animals learn by taking part, and good food helps. */
object Raising {
    const val MAX = 20

    /** At these levels it learns one of two things. */
    val CHOICES = listOf(5, 10, 20)

    fun start(level: Int): Int = 6 * (level - 1) * (level + 4)
    fun level(work: Int): Int = (MAX downTo 1).first { work >= start(it) }
    fun progress(work: Int): Pair<Int, Int> = level(work).let { l -> if (l == MAX) 1 to 1 else work - start(l) to start(l + 1) - start(l) }
}
