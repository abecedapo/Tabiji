package io.github.abecedapo.tabiji.learn

import io.github.abecedapo.tabiji.rules.SeededRandom

/** Three signs, and one of them leads on. On old stones they are whole sentences, and then [meaning] says which one is wanted. */
data class Junction(val target: String, val signs: List<String>, val meaning: String? = null)

data class CrossingState(
    val seed: Long,
    val round: Int,
    val randomState: Long,
    /** The lessons of everyone who takes part, by seat. */
    val levels: List<Set<String>>,
    /** Reads the signs and chooses. Everyone else knows the way and has to tell it. */
    val reader: Int,
    val junction: Junction,
    val passed: Int,
    val slips: Int,
    /** Words that went wrong once and come back. */
    val again: List<Pair<Int, String>>,
    val seen: List<String>,
    val over: Boolean,
) {
    fun checksum(): String {
        val text = "$seed|$round|$randomState|$reader|${junction.target}|${junction.signs}|$passed|$slips|$again|$over"
        var hash = -0x340d631b7bdddcdbL
        for (c in text) {
            hash = hash xor c.code.toLong()
            hash *= 0x100000001b3L
        }
        return java.lang.Long.toHexString(hash).padStart(16, '0')
    }
}

data class CrossingTurn(val round: Int, val reader: Int, val junction: Junction, val chosen: Int, val good: Boolean, val state: CrossingState)

/**
 * A reading puzzle for one or two. Each reads at their own level, so two very different learners can
 * solve it together: one sees the signs, the other sees where to go. Alone you see both.
 * Like a fight it is only a seed and a list of choices, so two devices always agree.
 */
class Crossing(private val lessons: Lessons, private val script: String) {
    private val chapter = lessons.chapter(script)
    private val sentences = chapter.kind == Teaches.SENTENCES

    /** What a lesson can write on a sign. */
    private val written: Map<String, List<String>> = chapter.lessons.associate { l -> l.id to if (sentences) lessons.inscriptions(l).map { it.right }.distinct() else l.words }
    private val source: Map<String, Exercise> = if (sentences) chapter.lessons.flatMap { lessons.inscriptions(it) }.associateBy { it.right } else emptyMap()

    fun start(seed: Long, levels: List<Set<String>>): CrossingState {
        val random = SeededRandom(seed)
        // Somebody has to be able to read. If nobody has learned anything yet, the first lesson is used.
        val useful = chapter.lessons.map { it.id }.filter { written.getValue(it).isNotEmpty() }
        val own = levels.map { l -> useful.filter { it in l }.toSet() }
        val fair = if (own.all { it.isEmpty() }) own.mapIndexed { i, _ -> if (i == 0) setOf(useful.first()) else emptySet() } else own
        val empty = CrossingState(seed, 0, random.state, fair, 0, Junction("", emptyList()), 0, 0, emptyList(), emptyList(), false)
        return next(empty)
    }

    /** Seats that have to choose: only the one who reads. */
    fun seats(state: CrossingState): List<Int> = if (state.over) emptyList() else listOf(state.reader)

    /** [sign] is the position from the left. A wrong way costs the bonus, never the crossing. */
    fun resolve(state: CrossingState, sign: Int): CrossingTurn {
        check(!state.over)
        val good = state.junction.signs.getOrNull(sign) == state.junction.target
        val target = state.reader to state.junction.target
        val after = state.copy(
            passed = state.passed + if (good) 1 else 0,
            slips = state.slips + if (good) 0 else 1,
            // The same word returns once more at the end, and then it does not matter how it goes.
            again = if (good || state.junction.target in state.seen.dropLast(1)) state.again else state.again + target,
        )
        return CrossingTurn(state.round, state.reader, state.junction, sign, good, next(after))
    }

    private fun next(state: CrossingState): CrossingState {
        val fresh = state.seen.distinct().size
        if (fresh >= LENGTH && state.again.isEmpty()) return state.copy(over = true)
        val random = SeededRandom(state.randomState)
        if (fresh >= LENGTH) {
            val (reader, word) = state.again.first()
            return state.copy(
                round = state.round + 1, reader = reader, junction = junction(word, pool(state.levels[reader]), random), again = state.again.drop(1), seen = state.seen + word,
            ).copy(randomState = random.state)
        }
        val readers = state.levels.indices.filter { state.levels[it].isNotEmpty() }
        val reader = readers[state.round % readers.size]
        val pool = pool(state.levels[reader])
        // The newest lesson comes up more often than the old ones.
        val newest = chapter.lessons.last { it.id in state.levels[reader] }.let { written.getValue(it.id) }
        val from = (if (random.below(100) < 45) newest else pool).filter { it !in state.seen }.ifEmpty { pool.filter { it !in state.seen } }.ifEmpty { pool }
        val word = from[random.below(from.size)]
        return state.copy(round = state.round + 1, reader = reader, junction = junction(word, pool, random), seen = state.seen + word).copy(randomState = random.state)
    }

    private fun pool(level: Set<String>): List<String> = chapter.lessons.filter { it.id in level }.flatMap { written.getValue(it.id) }

    /** Two wrong signs that look or sound close: they share signs with the right one if possible. */
    private fun junction(word: String, pool: List<String>, random: SeededRandom): Junction {
        source[word]?.let { e ->
            val signs = (e.wrong.take(2) + word).toMutableList()
            for (i in signs.lastIndex downTo 1) { val j = random.below(i + 1); signs[i] = signs.set(j, signs[i]) }
            return Junction(word, signs, e.show.removePrefix(MANNERS))
        }
        val sound = Kana.romaji(word)
        val others = pool.filter { it != word && Kana.romaji(it) != sound }
            .map { it to (it.count { c -> c in word } * 3 - kotlin.math.abs(it.length - word.length)) * 10 + random.below(25) }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).map { it.first }.take(2)
        val signs = (others + word).toMutableList()
        for (i in signs.lastIndex downTo 1) { val j = random.below(i + 1); signs[i] = signs.set(j, signs[i]) }
        return Junction(word, signs)
    }

    companion object {
        private const val MANNERS = "Politely: "

        /** Different words in one crossing. */
        const val LENGTH = 6
    }
}
