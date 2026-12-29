package io.github.abecedapo.tabiji.learn

import io.github.abecedapo.tabiji.rules.Lock
import io.github.abecedapo.tabiji.rules.Locksmith
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Stone

/**
 * The stone doors of the old mine. Three stones carry a picture, and a line of Japanese says which one is the
 * key. The line is as hard as the reader can manage, whoever stands at the stones.
 */
object Locks : Locksmith {
    /** Raise this whenever the same seed would give another door. */
    const val VERSION = 2

    private class Thing(val id: String, val kana: String, val lesson: String)
    private class Colour(val id: String, val kana: String)

    private val THINGS = listOf(Thing("fish", "さかな", "g1"), Thing("cat", "ねこ", "g1"), Thing("dog", "いぬ", "g1"), Thing("bird", "とり", "g5"))
    private val COLOURS = listOf(Colour("red", "あかい"), Colour("blue", "あおい"), Colour("white", "しろい"), Colour("black", "くろい"))

    /** Colours are taught in a3, so before that every stone is grey. */
    const val PLAIN = "grey"

    /** What somebody with these lessons can be asked. */
    internal fun tier(level: Set<String>): Int = when {
        "e24" in level -> 8
        "e12" in level -> 7
        "c2" in level -> 6
        "o2" in level -> 5
        "a3" in level -> 4
        "p2" in level -> 3
        "p1" in level -> 2
        "g2" in level -> 1
        else -> 0
    }

    override fun lock(random: SeededRandom, levels: List<Set<String>>, reader: Int, hands: Int, hard: Boolean): Lock {
        val best = tier(levels[reader])
        val tier = if (hard) best else maxOf(0, best - random.below(2))
        val things = THINGS.toMutableList().apply { mix(random) }.sortedByDescending { it.lesson == "g1" || it.lesson in levels[reader] }
        val (a, b, c) = things
        val (x, y) = COLOURS.toMutableList().apply { mix(random) }
        fun stone(t: Thing, colour: Colour? = null, large: Boolean = false) = Stone(t.id, colour?.id ?: PLAIN, large)
        fun en(t: Thing) = t.id

        /** The first stone is always the right one here, and then they are mixed. */
        fun mixed(clue: String, meaning: String, words: List<String>, vararg stones: Stone): Lock {
            val order = stones.indices.toMutableList().apply { mix(random) }
            return Lock(reader, hands, clue, meaning, order.map { stones[it] }, order.indexOf(0), words)
        }
        return when (tier) {
            0 -> mixed("${a.kana}。", "The ${en(a)}.", listOf(a.kana), stone(a), stone(b), stone(c))
            1 -> mixed("${b.kana}じゃない。${c.kana}じゃない。", "It is not the ${en(b)}. It is not the ${en(c)}.", listOf(b.kana, c.kana), stone(a), stone(b), stone(c))
            2 -> mixed("かぎは ${a.kana}だ。", "The key is the ${en(a)}.", listOf("かぎ", a.kana), stone(a), stone(b), stone(c))
            3 -> mixed("${b.kana}も ${c.kana}も かぎじゃない。", "Neither the ${en(b)} nor the ${en(c)} is the key.", listOf(b.kana, c.kana, "かぎ"), stone(a), stone(b), stone(c))
            4 -> if (random.below(2) == 0) mixed("かぎは ${x.kana} ${a.kana}だ。", "The key is the ${x.id} ${en(a)}.", listOf("かぎ", x.kana, a.kana), stone(a, x), stone(a, y), stone(b, x))
            else mixed("かぎは ${no(x.kana)}。おおきくない。", "The key is not ${x.id}. It is not big.", listOf("かぎ", x.kana, "おおきい"), stone(a, y), stone(a, y, large = true), stone(a, x))
            5 -> {
                // The same picture stands on both sides, and only one side is meant.
                val left = random.below(2) == 0
                val stones = listOf(stone(a, x), stone(b, y), stone(a, x))
                Lock(reader, hands, "かぎは ${a.kana}だ。${if (left) "みぎ" else "ひだり"}に ない。", "The key is the ${en(a)}. It is not on the ${if (left) "right" else "left"}.", stones, if (left) 0 else 2, listOf("かぎ", a.kana, if (left) "みぎ" else "ひだり"))
            }
            7 -> {
                // Two things at once: the colour and the size.
                val large = random.below(2) == 0
                mixed("かぎは ${x.kana.dropLast(1)}くて ${if (large) "おおきい" else "ちいさい"}。", "The key is ${x.id} and ${if (large) "big" else "small"}.", listOf("かぎ", x.kana, if (large) "おおきい" else "ちいさい"), stone(a, x, large), stone(a, x, !large), stone(a, y, large))
            }
            8 -> {
                // Only whoever looks at the stones as well knows which half of the sentence counts.
                val left = random.below(2) == 0
                val holds = random.below(2) == 0
                val side = if (left) "ひだり" else "みぎ"
                val at = if (holds == left) 0 else 2
                val stones = MutableList(3) { stone(c, y) }.also { it[1] = stone(c, y) }
                val (yes, no) = if (random.below(2) == 0) a to b else b to a
                stones[at] = stone(if (holds) yes else no, x)
                stones[2 - at] = stone(if (holds) no else yes, y)
                val key = stones.indexOfFirst { it.thing == (if (holds) yes else no).id }
                Lock(reader, hands, "${x.kana} いしが ${side}に あれば、 かぎは ${yes.kana}だ。 なければ、 ${no.kana}だ。", "If the ${x.id} stone is on the ${if (left) "left" else "right"}, the key is the ${en(yes)}. If not, it is the ${en(no)}.", stones, key, listOf("いし", "かぎ", x.kana, yes.kana, no.kana, side))
            }
            else -> {
                val right = random.below(2) == 0
                val at = if (right) random.below(2) else 1 + random.below(2)
                val key = if (right) at + 1 else at - 1
                val side = if (right) "みぎ" else "ひだり"
                val stones = MutableList(3) { stone(b, y) }.also { it[at] = stone(a, x); it[3 - at - key] = stone(if (random.below(2) == 0) a else c, y) }
                Lock(reader, hands, "かぎは ${x.kana} ${a.kana}の ${side}に ある。", "The key is to the ${if (right) "right" else "left"} of the ${x.id} ${en(a)}.", stones, key, listOf("かぎ", x.kana, a.kana, side))
            }
        }
    }

    private fun no(adjective: String) = adjective.dropLast(1) + "くない"

    private fun <T> MutableList<T>.mix(random: SeededRandom) {
        for (i in lastIndex downTo 1) { val j = random.below(i + 1); this[i] = set(j, this[i]) }
    }
}
