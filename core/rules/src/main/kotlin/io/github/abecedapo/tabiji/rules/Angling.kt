package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/** What the float shows while the bait is in the water. */
@Serializable
enum class Signal { QUIET, NIBBLE, BITE }

/** What a hooked fish does. It is always seen before the hands answer. */
@Serializable
enum class Act { RUN, REST, SHAKE }

/** What the hands do. */
@Serializable
enum class Hand { PULL, HOLD, GIVE }

/** How a kind of fish behaves. [rhythm] is its habit, one letter each: r runs, w waits, s shakes its head. */
@Serializable
data class Temper(val strength: Int, val rhythm: String, val nibbles: Int) {
    val acts: List<Act> get() = rhythm.map { when (it) { 'r' -> Act.RUN; 'w' -> Act.REST; 's' -> Act.SHAKE; else -> error("No act called $it") } }

    /** Milliseconds to answer a bite. Strong fish spit the hook out sooner. */
    fun window(skill: Int): Int = 1700 - 160 * strength + 40 * minOf(skill, 10)
}

/** What stands against the fish: the rod from 1 to 5, and the level of the skill. */
@Serializable
data class Tackle(val rod: Int = 1, val skill: Int = 1)

enum class LineEnd { FIGHTING, LANDED, SNAPPED, SLIPPED }

/** A fish on the line. [left] is what still has to be reeled in, [tension] tears at 100 and loses the hook at 0. */
@Serializable
data class Line(
    val temper: Temper, val tackle: Tackle, val left: Int, val whole: Int, val tension: Int,
    val turn: Int, val act: Act, val random: Long, val end: LineEnd = LineEnd.FIGHTING,
) {
    val over: Boolean get() = end != LineEnd.FIGHTING
    val tired: Boolean get() = turn > Angling.TIRED
}

/** Rules of fishing. Which fish bites is decided by the world, everything after that happens here. */
object Angling {
    const val TIRED = 8
    const val TIGHT = 80
    const val SLACK = 20

    /** The float before and at the bite. False signs come first, and never the same number twice in a row by habit. */
    fun signals(seed: Long, temper: Temper): List<Signal> {
        val random = SeededRandom(seed)
        val out = mutableListOf(Signal.QUIET)
        repeat(random.between(0, temper.nibbles)) {
            out += Signal.NIBBLE
            if (random.below(3) > 0) out += Signal.QUIET
        }
        return out + Signal.BITE
    }

    fun hooked(seed: Long, temper: Temper, tackle: Tackle): Line {
        val random = SeededRandom(seed xor 0x5EA)
        val left = 22 + 8 * temper.strength + random.below(7)
        return Line(temper, tackle, left, left, tension = 45, turn = 1, act = next(1, temper, random), random = random.state)
    }

    /** Mostly the habit of its kind, sometimes a surprise. */
    private fun next(turn: Int, temper: Temper, random: SeededRandom): Act =
        if (random.below(100) < 18) Act.entries[random.below(3)] else temper.acts[(turn - 1) % temper.rhythm.length]

    fun answer(line: Line, hand: Hand): Line {
        if (line.over) return line
        val random = SeededRandom(line.random)
        val s = maxOf(0, line.temper.strength - if (line.tired) 2 else 0)
        // A better rod and a calm hand take the edge off every jerk.
        val ease = maxOf(50, 108 - 8 * line.tackle.rod - 2 * minOf(line.tackle.skill, 12))
        fun jerk(amount: Int) = amount * ease / 100
        val (tension, left) = when (line.act) {
            Act.RUN -> when (hand) {
                Hand.PULL -> jerk(10 + 4 * s + 2 * s * s) to -5
                Hand.HOLD -> jerk(12 + 4 * s) to 1
                Hand.GIVE -> -14 to 2 + s / 2
            }
            Act.REST -> when (hand) {
                Hand.PULL -> jerk(9 + 2 * s) to -(13 + 2 * line.tackle.rod)
                Hand.HOLD -> -8 to -2
                Hand.GIVE -> -24 to 3
            }
            Act.SHAKE -> when (hand) {
                Hand.PULL -> jerk(8 + 4 * s + s * s) to -7
                Hand.HOLD -> jerk(4 + s) to -4
                Hand.GIVE -> -26 to 2
            }
        }
        val pull = (line.tension + tension + random.between(-2, 2)).coerceAtMost(100)
        val far = (line.left + left).coerceIn(0, line.whole + 20)
        val end = when {
            pull >= 100 -> LineEnd.SNAPPED
            pull <= 0 -> LineEnd.SLIPPED
            far == 0 -> LineEnd.LANDED
            else -> LineEnd.FIGHTING
        }
        val turn = line.turn + 1
        return line.copy(left = far, tension = pull.coerceAtLeast(0), turn = turn, act = if (end == LineEnd.FIGHTING) next(turn, line.temper, random) else line.act, random = random.state, end = end)
    }

    /** What a calm angler does here. Used for hints and for simulations. */
    fun best(line: Line): Hand = when (line.act) {
        Act.RUN -> if (line.tension <= SLACK + 4) Hand.HOLD else Hand.GIVE
        Act.REST -> if (line.tension >= TIGHT + 4) Hand.HOLD else Hand.PULL
        Act.SHAKE -> if (line.tension >= TIGHT + 8) Hand.GIVE else Hand.HOLD
    }
}
