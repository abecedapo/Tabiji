package io.github.abecedapo.tabiji.learn

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.SeededRandom

/** What somebody says before a round of a duel, and what it means. */
data class Stance(val text: String, val meaning: String)

/**
 * Everyone says in Japanese what they are about to do well. Each duellist gets the sentence of the other one at the
 * level where they stand themselves, so a beginner and an advanced reader can meet as equals.
 */
object Stances {
    /** The three moves of a duel that somebody can lean towards, with every form that the sentences need. */
    class Verb(
        val move: Choice, val plain: String, val english: String, val not: String, val polite: String, val notPolite: String, val past: String, val joined: String,
        val want: String, val wantNot: String, val let: String, val must: String,
    )

    val VERBS = listOf(
        Verb(Choice.ATTACK, "きる", "cut", "きらない", "きります", "きりません", "きった", "きって", "きりたい", "きりたくない", "きろう", "きらなければ"),
        Verb(Choice.BREAK, "たたく", "strike hard", "たたかない", "たたきます", "たたきません", "たたいた", "たたいて", "たたきたい", "たたきたくない", "たたこう", "たたかなければ"),
        Verb(Choice.GUARD, "まもる", "guard", "まもらない", "まもります", "まもりません", "まもった", "まもって", "まもりたい", "まもりたくない", "まもろう", "まもらなければ"),
    )

    /** Which kinds of sentences somebody with these lessons can read. The first one is a single word. */
    fun tiers(level: Set<String>): List<Int> = listOf(0) + listOf("v2" to 1, "v5" to 2, "e2" to 3, "e13" to 4, "e14" to 5, "e25" to 6, "e28" to 7, "e30" to 8, "e31" to 9).filter { it.first in level }.map { it.second }

    /** Mostly from the newest things that were learned, and sometimes from before. */
    fun say(lean: Choice, level: Set<String>, random: SeededRandom): Stance {
        val open = tiers(level)
        return say(lean, open[maxOf(0, open.lastIndex - minOf(random.below(4), random.below(4)))], random)
    }

    internal fun say(lean: Choice, tier: Int, random: SeededRandom): Stance {
        val v = VERBS.first { it.move == lean }
        val (a, b) = VERBS.filter { it != v }.let { if (random.below(2) == 0) it else it.reversed() }
        val first = random.below(2) == 0
        return when (tier) {
            0 -> Stance("${v.plain}。", "I ${v.english}.")
            // What somebody will not do says as much as what they will do.
            1 -> if (first) Stance("${a.not}。 ${v.plain}。", "I do not ${a.english}. I ${v.english}.") else Stance("${a.not}。 ${b.not}。", "I do not ${a.english}. I do not ${b.english}.")
            2 -> Stance("${a.past}。 いま ${v.plain}。", "I did ${a.english}. Now I ${v.english}.")
            3 -> if (first) Stance("${v.polite}。", "I ${v.english}, said politely.") else Stance("${a.notPolite}。 ${v.polite}。", "I do not ${a.english}. I ${v.english}.")
            4 -> if (first) Stance("${a.past}から、 いま ${v.plain}。", "Because I did ${a.english}, I now ${v.english}.") else Stance("つかれたから、 ${v.plain}。", "Because I am tired, I ${v.english}.")
            5 -> Stance("${a.past}けど、 いま ${v.plain}。", "I did ${a.english}, but now I ${v.english}.")
            6 -> if (first) Stance("${v.must} ならない。", "I must ${v.english}.") else Stance("${a.joined}は いけない。 ${v.must} ならない。", "I must not ${a.english}. I must ${v.english}.")
            7 -> if (first) Stance("${v.want}。", "I want to ${v.english}.") else Stance("${a.wantNot}。 ${v.want}。", "I do not want to ${a.english}. I want to ${v.english}.")
            8 -> if (first) Stance("${v.let}と おもう。", "I think I will ${v.english}.") else Stance("${a.let}と おもった けど、 ${v.plain}。", "I thought I would ${a.english}, but I ${v.english}.")
            else -> if (first) Stance("${v.plain} つもりだ。", "I intend to ${v.english}.") else Stance("${a.plain} つもりは ない。 ${v.plain} つもりだ。", "I do not intend to ${a.english}. I intend to ${v.english}.")
        }
    }
}
