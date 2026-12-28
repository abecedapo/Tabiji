package io.github.abecedapo.tabiji.rules

/**
 * SplitMix64. The whole state is one number, so it travels inside [FightState] and two phones
 * that start from the same seed draw the same values. Only integer arithmetic is used, because
 * floating point results may differ between devices.
 */
internal class SeededRandom(var state: Long) {
    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** A value from 0 until [bound]. */
    fun below(bound: Int): Int {
        require(bound > 0)
        return ((nextLong() ushr 33) % bound).toInt()
    }

    /** A value from [low] to [high], both included. */
    fun between(low: Int, high: Int): Int = low + below(high - low + 1)
}
