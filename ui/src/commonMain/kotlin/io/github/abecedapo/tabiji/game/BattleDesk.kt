package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Battle
import io.github.abecedapo.tabiji.learn.Challenge
import io.github.abecedapo.tabiji.learn.Chapter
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
    /** Something new is explained first, and the question waits behind it. */
    val teaches: Boolean = false,
) {
    val question: Question get() = challenge.question
}

/** How the last answer went. A wrong one stays until it was [read]. */
data class Told(val question: Question, val verdict: Verdict, val deed: Deed, val turn: Int, val read: Boolean = false) {
    val waits: Boolean get() = !verdict.good && !read
}

/** Chooses what a fight teaches and asks, and brings back what went wrong before the fight is over. */
internal class BattleDesk(private val teacher: Teacher, private val random: Random) {
    private class Missed(val question: Question, val strikes: Boolean, val from: Int)

    private val battle = Battle(teacher)
    private val missed = mutableListOf<Missed>()
    private var asked = 0
    private var strikes = 0
    /** What this fight can still teach. */
    private var room = ROOM

    /** The questions of a final exam, and how they were answered. */
    private var exam: List<Challenge>? = null
    val marks = mutableListOf<Pair<String, Boolean>>()

    fun begin(chapter: Chapter? = null) {
        exam = chapter?.let { battle.exam(it, random) }
        marks.clear()
        missed.clear()
        asked = 0
        strikes = 0
        room = ROOM
    }

    fun ask(study: Study, day: Long, fight: FightState, seat: Int, turn: Int, calm: Boolean, shared: Boolean): Asking {
        asked++
        // An exam teaches nothing, forgives nothing, and has a clock on everything.
        exam?.let { deck -> return Asking(deck[(asked - 1) % deck.size].let { if (calm) it.copy(seconds = it.seconds?.times(2)) else it }, turn, fight.yours) }
        if (fight.yours) strikes++
        val heavy = fight.intent as? Intent.Heavy
        val challenge = when {
            heavy != null -> battle.call(heavy.call, heavy.direction)
            else -> again(fight.yours) ?: if (fight.yours) strike(study, day, fight) else battle.ward(study, day, random, fight.sign(seat))
        }
        return Asking(
            challenge.copy(seconds = challenge.seconds?.takeIf { !calm }?.let { if (shared) it * 3 / 2 else it }), turn, fight.yours,
            blind = heavy != null && fight.activeSeats.size > 1 && heavy.wordSeat != seat, teaches = challenge.teach != null,
        )
    }

    private fun strike(study: Study, day: Long, fight: FightState): Challenge {
        val few = study.cards.size < FEW
        val new = room > 0 && (few || strikes % 2 == 0) && teacher.due(study, day).size <= BACKLOG
        val fresh = if (!new) null else if (strikes % 6 == 0) battle.word(study, day, random) ?: battle.next(study, random) else battle.next(study, random) ?: battle.word(study, day, random)
        if (fresh != null) room -= if (fresh.teach!!.card.startsWith(Teacher.WORD)) 1 else battle.effort(study)
        return fresh ?: battle.strike(study, day, random, hard(fight.breed)) ?: battle.next(study, random) ?: battle.ward(study, day, random, false).copy(seconds = null)
    }

    /** Files the answer. The second value names the lessons and chapters that are finished with it. */
    fun answered(asking: Asking, good: Boolean, study: Study, day: Long): Pair<Study, List<String>> {
        val q = asking.question
        if (q.card.isEmpty()) return study to emptyList()
        if (exam != null) {
            marks += q.card to good
            return study to emptyList()
        }
        val teach = asking.challenge.teach
        // Something new was only just shown. It has to be known once more later on.
        if (!good || teach != null) missed += Missed(q, asking.strikes, asked)
        return battle.finished(if (teach == null) study else battle.learned(study, teach, good, day), day)
    }

    fun ready(study: Study): Chapter? = battle.ready(study)

    private fun again(strikes: Boolean): Challenge? {
        val back = missed.firstOrNull { it.strikes == strikes && asked - it.from >= LATER } ?: return null
        missed -= back
        val q = back.question
        return Challenge(q.copy(options = q.options.shuffled(random)), if (strikes) null else Battle.seconds(q), tiles = if (q.ask == Ask.BUILD) teacher.tiles(q) else 0)
    }

    companion object {
        /** After so many other questions a mistake is asked again. */
        private const val LATER = 3

        /** New things in one fight. A rule or a kanji counts twice. */
        private const val ROOM = 5
        private const val FEW = 6

        /** With more than this to repeat, nothing new is added. */
        private const val BACKLOG = 25

        /** How many percent of the questions of an enemy are about sentences and kanji, for those who know any. */
        fun hard(breed: Breed): Int = when (breed.id) {
            "boar", "wolf", "spider" -> 20
            "slime", "salamander", "bats", "crab", "wisp" -> 35
            "guardian", "kappa", "umbrella", "eel", "mask", "soldier" -> 50
            else -> 65
        }
    }
}
