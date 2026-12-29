package io.github.abecedapo.tabiji.learn

/** How kana sound, and which ways of typing them count as right. */
object Kana {
    private val basic: Map<String, List<String>> = buildMap {
        fun row(kana: String, vararg sounds: String) = kana.split(' ').zip(sounds).forEach { (k, s) -> put(k, s.split('/')) }
        row("あ い う え お", "a", "i", "u", "e", "o")
        row("か き く け こ", "ka", "ki", "ku", "ke", "ko")
        row("さ し す せ そ", "sa", "shi/si", "su", "se", "so")
        row("た ち つ て と", "ta", "chi/ti", "tsu/tu", "te", "to")
        row("な に ぬ ね の", "na", "ni", "nu", "ne", "no")
        row("は ひ ふ へ ほ", "ha", "hi", "fu/hu", "he", "ho")
        row("ま み む め も", "ma", "mi", "mu", "me", "mo")
        row("や ゆ よ", "ya", "yu", "yo")
        row("ら り る れ ろ", "ra", "ri", "ru", "re", "ro")
        row("わ を ん", "wa", "wo/o", "n/nn/n'")
        row("が ぎ ぐ げ ご", "ga", "gi", "gu", "ge", "go")
        row("ざ じ ず ぜ ぞ", "za", "ji/zi", "zu", "ze", "zo")
        row("だ ぢ づ で ど", "da", "ji/di/dji", "zu/du/dzu", "de", "do")
        row("ば び ぶ べ ぼ", "ba", "bi", "bu", "be", "bo")
        row("ぱ ぴ ぷ ぺ ぽ", "pa", "pi", "pu", "pe", "po")
        for ((k, s) in listOf("き" to "ky", "に" to "ny", "ひ" to "hy", "み" to "my", "り" to "ry", "ぎ" to "gy", "び" to "by", "ぴ" to "py", "し" to "sh/sy", "ち" to "ch/ty/cy/chy", "じ" to "j/jy/zy")) {
            for ((small, vowel) in listOf("ゃ" to "a", "ゅ" to "u", "ょ" to "o")) put(k + small, s.split('/').map { it + vowel })
        }
        row("ふぁ ふぃ ふぇ ふぉ", "fa", "fi", "fe", "fo")
        row("てぃ でぃ うぃ うぇ うぉ", "ti", "di", "wi", "we", "wo")
        row("ちぇ しぇ じぇ", "che", "she/sye", "je")
    }

    /** Sentences also have marks, which are not spoken. */
    private val marks = mapOf("、" to ", ", "。" to ". ", "？" to "?", "＿" to "_", " " to " ")

    private const val SMALL_TSU = "っ"
    private const val LONG = "ー"

    fun isHiragana(c: Char) = c in '\u3041'..'\u3096'
    fun isKatakana(c: Char) = c in '\u30a1'..'\u30fc'

    /** Both scripts share one table. */
    private fun hiragana(text: String) = text.map { if (it in '\u30a1'..'\u30f6') it - 0x60 else it }.joinToString("")

    /** Splits a word into beats: single signs, and signs joined with a small one. */
    fun beats(kana: String): List<String> = buildList {
        val text = hiragana(kana)
        var i = 0
        while (i < text.length) {
            val two = text.substring(i, minOf(i + 2, text.length))
            if (two.length == 2 && two in basic) { add(two); i += 2 } else { add(text[i].toString()); i++ }
        }
    }

    /** The usual spelling. Written letter by letter, so おう is ou. A long line repeats as a line over the vowel. */
    fun romaji(kana: String): String {
        val out = StringBuilder()
        var stop = false
        for (beat in beats(kana)) {
            when (beat) {
                SMALL_TSU -> stop = true
                LONG -> if (out.isNotEmpty()) out[out.length - 1] = overline(out.last())
                in marks -> out.append(marks.getValue(beat))
                else -> {
                    val sound = basic[beat]?.first() ?: error("$beat in $kana is not kana")
                    if (stop) out.append(if (sound.startsWith("ch")) 't' else sound[0])
                    stop = false
                    out.append(sound)
                }
            }
        }
        return out.toString().trimEnd(' ', '.')
    }

    /** Whether every sign of [text] is kana or a mark, so that it can be spelled. */
    fun spells(text: String): Boolean = beats(text).all { it in basic || it in marks || it == SMALL_TSU || it == LONG }

    private fun overline(vowel: Char) = when (vowel) { 'a' -> 'ā'; 'i' -> 'ī'; 'u' -> 'ū'; 'e' -> 'ē'; 'o' -> 'ō'; else -> vowel }

    /** Whether [typed] is a way to write [kana] in Latin letters. Every common system counts. */
    fun accepts(kana: String, typed: String): Boolean {
        val clean = typed.lowercase().filter { !it.isWhitespace() }
        return clean.isNotEmpty() && spellings(clean).any { matches(beats(kana), 0, it, 0, false) }
    }

    /** A line over a vowel can stand for more than one spelling. */
    private fun spellings(text: String): List<String> = text.fold(listOf("")) { all, c ->
        val ways = when (c) {
            'ā', 'â' -> listOf("aa"); 'ī', 'î' -> listOf("ii"); 'ū', 'û' -> listOf("uu")
            'ē', 'ê' -> listOf("ee", "ei"); 'ō', 'ô' -> listOf("oo", "ou")
            '’', '`' -> listOf("'")
            else -> listOf(c.toString())
        }
        all.flatMap { a -> ways.map { a + it } }.take(64)
    }

    private fun matches(beats: List<String>, i: Int, text: String, at: Int, stop: Boolean): Boolean {
        if (i == beats.size) return at == text.length && !stop
        val beat = beats[i]
        if (beat == SMALL_TSU) return matches(beats, i + 1, text, at, true)
        if (beat == LONG) {
            if (at == 0 || at >= text.length) return false
            val before = text.substring(0, at).trimEnd('-').lastOrNull()
            return (text[at] == '-' || text[at] == before || (before == 'o' && text[at] == 'u') || (before == 'e' && text[at] == 'i')) && matches(beats, i + 1, text, at + 1, stop)
        }
        for (sound in basic[beat] ?: return false) {
            var from = at
            if (stop) {
                val double = text.getOrNull(at) ?: return false
                if (double != sound[0] && !(double == 't' && sound.startsWith("ch"))) continue
                from++
            }
            if (text.startsWith(sound, from) && matches(beats, i + 1, text, from + sound.length, false)) return true
        }
        // Before b, m and p many people write m.
        val next = beats.getOrNull(i + 1)?.let { basic[it]?.first()?.firstOrNull() }
        return beat == "ん" && !stop && text.getOrNull(at) == 'm' && next != null && next in "bmp" && matches(beats, i + 1, text, at + 1, false)
    }
}
