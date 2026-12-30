package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/*
 * Every day has one contest of each kind, and it is the same one for everybody: the same fish, the same trails.
 * All of them use borrowed things, so it does not matter what somebody owns. Each can be tried once a day.
 */

@Serializable
enum class Discipline(val title: String, /** How many tries belong to it. */ val tries: Int) {
    FISHING("Three casts", 3), TRACKING("Two trails", 2), WORDS("Twelve words", 12);

    val id: String get() = name.lowercase()
}

object Contest {
    /** Things that lie ready for everybody. */
    val TACKLE = Tackle(rod = 3, skill = 5)
    const val AIM = 14
    const val SKILL = 5

    /** The seed of one try. It follows from the day alone, so friends meet the same fish without any server. */
    fun seed(day: Long, discipline: Discipline, attempt: Int): Long =
        SeededRandom(day * 1_000_003L + discipline.ordinal * 7919L + attempt * 104_729L).nextLong()

    /** Landed fish count for their strength and a little for speed. One that got away still counts for how close it was. */
    fun points(line: Line): Int = when (line.end) {
        LineEnd.LANDED -> 40 + 12 * line.temper.strength + 2 * maxOf(0, 14 - line.turn)
        else -> maxOf(0, (line.whole - line.left) * 20 / line.whole)
    }

    fun points(stalk: Stalk): Int = when (stalk.end) {
        StalkEnd.SHOT -> when (stalk.shot) { Shot.CLEAN -> 90; Shot.FAIR -> 65; Shot.POOR -> 35; else -> 5 } + 2 * maxOf(0, stalk.light - stalk.turn)
        // Coming so close that one can only look is worth as much as a clean shot.
        StalkEnd.WATCHED -> 95 + 2 * maxOf(0, stalk.light - stalk.turn)
        else -> maxOf(0, (stalk.beast.distance - stalk.distance) * 3)
    }

    /** [answers] in their order. A row of right answers is worth more than the same number with holes in it. */
    fun points(answers: List<Boolean>): Int {
        var row = 0
        var longest = 0
        answers.forEach { row = if (it) row + 1 else 0; longest = maxOf(longest, row) }
        return 10 * answers.count { it } + 5 * longest
    }

    /** What somebody from the village reaches who does the right thing in [skill] of 100 cases. */
    fun villager(day: Long, who: Int, discipline: Discipline, skill: Int, fish: List<Temper>, beasts: List<Beast>): Int {
        val random = SeededRandom(day * 31 + who * 977L + discipline.ordinal)
        fun knows() = random.below(100) < skill
        return when (discipline) {
            Discipline.FISHING -> (0 until discipline.tries).sumOf { n ->
                if (random.below(100) >= 60 + skill * 2 / 5) return@sumOf 0
                var line = Angling.hooked(seed(day, discipline, n), fish[n], TACKLE)
                while (!line.over) line = Angling.answer(line, if (knows()) Angling.best(line) else Hand.entries[random.below(3)])
                points(line)
            }
            Discipline.TRACKING -> (0 until discipline.tries).sumOf { n ->
                var s = Tracking.start(seed(day, discipline, n), beasts[n], SKILL, AIM, quiet = false, lost = if (knows()) 0 else 3)
                while (!s.over) s = Tracking.move(s, if (knows()) Tracking.best(s) else Move.entries[random.below(3)])
                points(s)
            }
            Discipline.WORDS -> points(List(discipline.tries) { knows() })
        }
    }
}
