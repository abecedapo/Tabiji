package io.github.abecedapo.tabiji.rules

/**
 * One very strong fish on one line, for one or two people. Only one holds the line. With two of them the
 * holder feels how tight it is, and the other one sees what the fish does. After a few turns they change places.
 */
data class Haul(val line: Line, val size: Int) {
    val holder: Int get() = if (size == 1) 0 else ((line.turn - 1) / SHIFT) % size
    val over: Boolean get() = line.over
    val landed: Boolean get() = line.end == LineEnd.LANDED

    /** Both devices have to arrive at the same number after every turn. */
    fun checksum(): String {
        val text = "$HAUL_VERSION|$size|${line.left}|${line.tension}|${line.turn}|${line.act}|${line.random}|${line.end}"
        var h = -0x340d631b7bdddcdbL
        for (b in text.encodeToByteArray()) h = (h xor (b.toLong() and 0xff)) * 0x100000001b3L
        return java.lang.Long.toHexString(h).padStart(16, '0')
    }

    companion object {
        /** Raise this whenever the same seed and hands would end differently. */
        const val HAUL_VERSION = 1
        const val SHIFT = 3

        /** Everyone uses the same line, so it does not matter what they own. */
        private val TACKLE = Tackle(rod = 3, skill = 4)

        fun start(seed: Long, temper: Temper, size: Int) = Haul(Angling.hooked(seed, temper, TACKLE), size)
    }

    fun answer(hand: Hand): Haul = copy(line = Angling.answer(line, hand))
}

/** One turn of a [Haul]: what the fish did, what the hands did, and what came of it. */
data class HaulTurn(val turn: Int, val act: Act, val hand: Hand, val state: Haul)
