package io.github.abecedapo.tabiji.rules

/*
 * Two people, no enemy, and nobody gets hurt for real. Both choose at the same time. Everyone leans towards one
 * move in every round, which makes that move stronger, and the other one can read it, because it is said in Japanese.
 * So a duel is won by reading, and by knowing that one is read as well.
 *
 * The moves are choices that the server knows already: ATTACK is a cut, BREAK a heavy blow, GUARD a guard,
 * POTION a deep breath, and WORD a strike with a word.
 */

/** Raise this whenever the same seed and moves would give another duel. */
const val DUEL_VERSION = 1

data class Duelist(val seat: Int, val hp: Int, val maxHp: Int, val focus: Int, /** The move that is stronger in this round. */ val lean: Choice) {
    val standing: Boolean get() = hp > 0
}

enum class DuelEnd { FIRST, SECOND, DRAW }

data class DuelState(val seed: Long, val round: Int, val random: Long, val duelists: List<Duelist>, val end: DuelEnd? = null) {
    val over: Boolean get() = end != null
    fun other(seat: Int): Duelist = duelists[1 - seat]

    /** Whether this seat has won, or null for a draw or an open duel. */
    fun won(seat: Int): Boolean? = when (end) { null, DuelEnd.DRAW -> null; DuelEnd.FIRST -> seat == 0; DuelEnd.SECOND -> seat == 1 }

    fun checksum(): String = StableHash.of("$DUEL_VERSION|$seed|$round|$random|$end|" + duelists.joinToString(";") { "${it.hp},${it.focus},${it.lean}" })
}

/** What one round did to one of the two. */
data class Exchange(val move: Choice, val lean: Choice, val dealt: Int, val healed: Int)

data class DuelRound(val round: Int, val sides: List<Exchange>, val state: DuelState)

object Duel {
    const val ROUNDS = 20
    const val FOCUS = 5
    const val WORD_COST = 4
    val LEANS = listOf(Choice.ATTACK, Choice.BREAK, Choice.GUARD)
    val MOVES = LEANS + listOf(Choice.POTION, Choice.WORD)

    private const val HEALTH = 90
    private const val STRENGTH = 14

    /** Both get the same wooden sword and the same health. With their own gear the stronger one would win every time. */
    fun start(seed: Long): DuelState =
        lean(DuelState(seed, 1, 0, List(2) { Duelist(it, HEALTH, HEALTH, 1, Choice.ATTACK) }), SeededRandom(seed))

    private fun lean(s: DuelState, random: SeededRandom): DuelState =
        s.copy(duelists = s.duelists.map { it.copy(lean = LEANS[random.below(3)]) }, random = random.state)

    fun choices(s: DuelState, seat: Int): List<Choice> = if (s.over) emptyList() else MOVES.filter { it != Choice.WORD || s.duelists[seat].focus >= WORD_COST }

    /** How hard [mine] lands on somebody who does [theirs], in percent. */
    fun force(mine: Choice, lean: Choice, theirs: Choice, theirLean: Choice): Int {
        val leaned = if (mine == lean) 150 else 100
        val behind = theirs == Choice.GUARD && theirLean == Choice.GUARD
        return when (mine) {
            Choice.ATTACK -> when (theirs) { Choice.ATTACK, Choice.WORD -> 100; Choice.BREAK -> 130; Choice.GUARD -> if (behind) 0 else 20; else -> 120 }
            Choice.BREAK -> when (theirs) { Choice.BREAK -> 150; Choice.GUARD -> if (behind) 110 else 160; Choice.POTION -> 180; else -> 0 }
            // Whoever guards a cut answers it.
            Choice.GUARD -> if (theirs == Choice.ATTACK) 70 else 0
            Choice.WORD -> if (theirs == Choice.BREAK) 170 else 140
            else -> 0
        } * leaned / 100
    }

    /** A missing move is a guard, like everywhere else. A word without focus is a cut. */
    fun resolve(s: DuelState, moves: Map<Int, Choice>): DuelRound {
        check(!s.over)
        val random = SeededRandom(s.random)
        val done = s.duelists.map { d -> (moves[d.seat] ?: Choice.GUARD).let { if (it !in MOVES) Choice.GUARD else if (it == Choice.WORD && d.focus < WORD_COST) Choice.ATTACK else it } }
        val sides = s.duelists.map { d ->
            val foe = s.other(d.seat)
            val base = STRENGTH * random.between(92, 115)
            Exchange(done[d.seat], d.lean, base * force(done[d.seat], d.lean, done[1 - d.seat], foe.lean) / 10_000, if (done[d.seat] == Choice.POTION) minOf(d.maxHp * 8 / 100, d.maxHp - d.hp) else 0)
        }
        val after = s.duelists.map { d ->
            val gained = 1 + (if (done[d.seat] == Choice.POTION) 2 else 0) + (if (done[d.seat] == Choice.GUARD) 1 else 0) - (if (done[d.seat] == Choice.WORD) WORD_COST else 0)
            // The breath comes first, then what the other one does.
            d.copy(hp = maxOf(0, d.hp + sides[d.seat].healed - sides[1 - d.seat].dealt), focus = (d.focus + gained).coerceIn(0, FOCUS))
        }
        val share = after.map { it.hp * 1000 / it.maxHp }
        val end = when {
            after.all { it.standing } && s.round < ROUNDS -> null
            share[0] == share[1] -> DuelEnd.DRAW
            else -> if (share[0] > share[1]) DuelEnd.FIRST else DuelEnd.SECOND
        }
        val next = s.copy(duelists = after, round = s.round + 1, random = random.state, end = end)
        return DuelRound(s.round, sides, if (end == null) lean(next, random) else next)
    }
}

/**
 * Somebody to spar with who is not a player. [habits] are how much they like a cut, a heavy blow, a guard and a breath.
 * [reads] says in percent how often they notice what the other one leans towards.
 */
data class Sparring(val habits: List<Int>, val reads: Int, /** How often they use their own lean, on top of the habit. */ val leans: Int = 40) {
    fun move(s: DuelState, seat: Int, random: SeededRandom): Choice {
        val me = s.duelists[seat]
        val foe = s.other(seat)
        if (me.focus >= Duel.WORD_COST && random.below(100) < 55) return Choice.WORD
        if (random.below(100) < reads) return answerTo(foe.lean)
        if (random.below(100) < leans) return me.lean
        var n = random.below(habits.sum())
        habits.forEachIndexed { i, h -> n -= h; if (n < 0) return Duel.MOVES[i] }
        return Choice.GUARD
    }

    companion object {
        /** What beats a move. */
        fun answerTo(move: Choice): Choice = when (move) { Choice.ATTACK -> Choice.GUARD; Choice.BREAK -> Choice.ATTACK; Choice.GUARD -> Choice.BREAK; else -> Choice.BREAK }
    }
}
