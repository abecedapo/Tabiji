package io.github.abecedapo.tabiji.rules

/**
 * What somebody can do in a duel, and the names of what Japanese adds to a fight. A fight itself is decided by [Deed].
 */
enum class Choice {
    ATTACK,
    BREAK,
    GUARD,
    POTION,
    BRACE_LEFT,
    BRACE_RIGHT,
    BRACE_ABOVE,

    /** Learned with the lessons. In a fight they work by themselves, see [Fight]. */
    WORD, SHIELD, COUNTER, SPELL;

    /** How the server knows it. The numbers were free, so nothing had to change there. */
    val wire: String get() = if (this < WORD) name else "${ordinal - WORD.ordinal}"

    companion object {
        val JAPANESE = listOf(WORD, SHIELD, COUNTER, SPELL)
        fun of(wire: String): Choice = wire.toIntOrNull()?.let { JAPANESE[it] } ?: valueOf(wire)
    }
}
