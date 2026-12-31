package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Battle
import io.github.abecedapo.tabiji.learn.Challenge
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Deed
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.ui.call
import kotlin.random.Random

/** What a fight asks right now. [turn] names the round that it belongs to. */
data class Asking(
    val challenge: Challenge,
    val turn: Int,
    /** A right answer hits. Otherwise it blocks. */
    val strikes: Boolean,
    /** Only somebody else sees the word, and has to say it. */
    val blind: Boolean = false,
    /** The time is nearly over, and only half of the blow can still be blocked. */
    val late: Boolean = false,
) {
    val question: Question get() = challenge.question
}

/** How the last answer went. A wrong one stays until it was [read]. */
data class Told(val question: Question, val verdict: Verdict, val deed: Deed, val turn: Int, val read: Boolean = false) {
    val waits: Boolean get() = !verdict.good && !read
}

/** Chooses what a fight asks, and brings back what went wrong before the fight is over. */
internal class BattleDesk(private val teacher: Teacher, private val random: Random) {
    private class Missed(val question: Question, val strikes: Boolean, val from: Int)

    private val battle = Battle(teacher)
    private val told = mutableSetOf<String>()
    private val missed = mutableListOf<Missed>()
    private var asked = 0

    fun begin() {
        told.clear()
        missed.clear()
        asked = 0
    }

    fun ask(study: Study, day: Long, fight: FightState, seat: Int, turn: Int, calm: Boolean, shared: Boolean): Asking {
        asked++
        val heavy = fight.intent as? Intent.Heavy
        val challenge = when {
            heavy != null -> battle.call(heavy.call, heavy.direction)
            else -> again(fight.yours) ?: if (fight.yours) battle.strike(study, day, random, hard(fight.breed), told) else battle.ward(study, day, random, fight.sign(seat), told)
        }
        challenge.hint?.let { told += challenge.question.card.removePrefix(Teacher.WORD) }
        return Asking(
            challenge.copy(seconds = challenge.seconds?.takeIf { !calm }?.let { if (shared) it * 3 / 2 else it }), turn, fight.yours,
            blind = heavy != null && fight.activeSeats.size > 1 && heavy.wordSeat != seat,
        )
    }

    fun answered(asking: Asking, good: Boolean, study: Study, day: Long): Study {
        val q = asking.question
        // A new word was only shown the first time. It has to be known once more without help.
        if (q.card.isNotEmpty() && (!good || asking.challenge.hint != null)) missed += Missed(q, asking.strikes, asked)
        return if (good) battle.met(study, q, day) else study
    }

    private fun again(strikes: Boolean): Challenge? {
        val back = missed.firstOrNull { it.strikes == strikes && asked - it.from >= LATER } ?: return null
        missed -= back
        val q = back.question
        return Challenge(q.copy(options = q.options.shuffled(random)), if (strikes) null else Battle.seconds(q), tiles = if (q.ask == Ask.BUILD) teacher.tiles(q) else 0)
    }

    companion object {
        /** After so many other questions a mistake is asked again. */
        private const val LATER = 3

        /** How many percent of the questions of an enemy are about sentences and kanji, for those who know any. */
        fun hard(breed: Breed): Int = when (breed.id) {
            "boar", "wolf", "spider" -> 20
            "slime", "salamander", "bats", "crab", "wisp" -> 35
            "guardian", "kappa", "umbrella", "eel", "mask", "soldier" -> 50
            else -> 65
        }
    }
}
