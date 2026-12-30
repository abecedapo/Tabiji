package io.github.abecedapo.tabiji.rules

/** A short fingerprint of a text that is the same on every device (FNV-1a). */
internal object StableHash {
    fun of(text: String): String {
        var h = -0x340d631b7bdddcdbL
        for (b in text.encodeToByteArray()) h = (h xor (b.toLong() and 0xff)) * 0x100000001b3L
        return java.lang.Long.toHexString(h).padStart(16, '0')
    }
}
