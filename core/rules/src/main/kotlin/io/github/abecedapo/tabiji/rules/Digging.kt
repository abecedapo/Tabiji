package io.github.abecedapo.tabiji.rules

/*
 * A shaft in the rock. Every swing brings one layer to light and makes the ceiling weaker, and the lamp
 * only burns for so many turns. The question is never how, but when to stop.
 */

enum class Rock(val title: String, /** What one swing takes from the ceiling. */ val low: Int, val high: Int) {
    EARTH("Loose earth", 14, 26), SLATE("Slate", 11, 20), GRANITE("Granite", 7, 14)
}

/** What can lie in a layer: [item] is null for bare rock. It appears from the depth [from] on. */
data class Lode(val item: String?, val weight: Int, val from: Int = 1)

enum class Stroke { SWING, TAP, PROP }

enum class DigEnd {
    /** Climbed out, by choice or because the lamp went out. */
    OUT,
    DARK,
    /** The ceiling came down. Half of the find stays below. */
    BURIED
}

data class Shaft(
    val rock: Rock,
    val layers: List<String?>,
    val random: Long,
    val light: Int,
    val depth: Int = 0,
    /** How well the ceiling holds, from 100 to 0. */
    val firm: Int = 100,
    /** Layers below this one that the ear knows. */
    val heard: Int = 0,
    val free: Boolean = false,
    val found: List<String> = emptyList(),
    val end: DigEnd? = null,
) {
    val over: Boolean get() = end != null

    /** What tapping told about the next layers, nearest first. Null is bare rock. */
    val ahead: List<String?> get() = layers.drop(depth).take(heard)

    /** The most that the next swing can take. If the ceiling has no more than that, it may come down. */
    val worst: Int get() = rock.high + 2 * depth
}

object Digging {
    const val LIGHT = 9
    const val PROP = 32
    private const val LAYERS = 24

    fun open(seed: Long, rock: Rock, lodes: List<Lode>, skill: Int, ear: Boolean = false): Shaft {
        val random = SeededRandom(seed)
        val layers = List(LAYERS) { i ->
            val table = lodes.filter { it.from <= i + 1 }
            var roll = random.below(table.sumOf { it.weight })
            table.first { roll -= it.weight; roll < 0 }.item
        }
        return Shaft(rock, layers, random.state, light = LIGHT + skill / 3, free = ear)
    }

    /** [Stroke.PROP] uses up a piece of wood, which is the business of the world. */
    fun stroke(s: Shaft, stroke: Stroke): Shaft {
        check(!s.over)
        val random = SeededRandom(s.random)
        val after = when (stroke) {
            Stroke.TAP -> s.copy(heard = 3, light = s.light - if (s.free) 0 else 1, free = false)
            Stroke.PROP -> s.copy(firm = minOf(100, s.firm + PROP), light = s.light - 1)
            Stroke.SWING -> {
                val firm = s.firm - random.between(s.rock.low, s.rock.high) - 2 * s.depth
                val found = s.found + listOfNotNull(s.layers.getOrNull(s.depth))
                if (firm <= 0) s.copy(firm = 0, depth = s.depth + 1, found = found.take((found.size + 1) / 2), end = DigEnd.BURIED)
                else s.copy(firm = firm, depth = s.depth + 1, found = found, heard = maxOf(0, s.heard - 1), light = s.light - 1)
            }
        }
        return after.copy(random = random.state, end = after.end ?: DigEnd.DARK.takeIf { after.light <= 0 })
    }

    fun leave(s: Shaft): Shaft = s.copy(end = DigEnd.OUT)
}
