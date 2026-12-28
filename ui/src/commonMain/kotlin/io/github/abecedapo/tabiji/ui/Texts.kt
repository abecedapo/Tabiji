package io.github.abecedapo.tabiji.ui

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Direction
import io.github.abecedapo.tabiji.rules.FightEvent
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Outcome

/** The Japanese word on one screen and its meaning on the other. */
val Direction.japanese: String
    get() = when (this) {
        Direction.LEFT -> "ひだり"
        Direction.RIGHT -> "みぎ"
        Direction.ABOVE -> "うえ"
    }

class ChoiceText(val label: String, val icon: Icon, val help: String?)

fun Choice.text(potions: Int): ChoiceText = when (this) {
    Choice.ATTACK -> ChoiceText("Attack", Icon.ATTACK, "Deal damage")
    Choice.BREAK -> ChoiceText("Break", Icon.BREAK, "Lower its stance")
    Choice.GUARD -> ChoiceText("Guard", Icon.GUARD, "Take less damage")
    Choice.POTION -> ChoiceText("Remedy $potions", Icon.POTION, "Recover health")
    Choice.BRACE_LEFT -> ChoiceText("Left", Icon.LEFT, null)
    Choice.BRACE_RIGHT -> ChoiceText("Right", Icon.RIGHT, null)
    Choice.BRACE_ABOVE -> ChoiceText("Above", Icon.ABOVE, null)
}

const val STANCE_HELP = "Break its stance down to zero and it loses its move."

enum class Tone { PLAIN, SPECIAL, HURT, GOOD }

/** One line of the history: an icon, a few words and a number. */
class LogLine(val icon: Icon, val text: String, val value: String? = null, val tone: Tone = Tone.PLAIN, val weight: Int = 1)

/** What the enemy does next. The [note] says only what the screen does not show elsewhere. */
class IntentText(val icon: Icon, val text: String, val note: String? = null)

/** Puts the fight into words from one player's point of view. */
class Teller(private val mySeat: Int, private val names: Map<Int, String>, private val enemy: String = "Boar") {
    private fun me(seat: Int) = seat == mySeat
    private fun who(seat: Int) = if (me(seat)) "You" else names[seat] ?: "Your friend"
    private fun whom(seat: Int) = if (me(seat)) "you" else names[seat] ?: "your friend"

    fun intent(intent: Intent): IntentText = when (intent) {
        is Intent.Strike -> IntentText(Icon.CLAW, "Strikes ${whom(intent.seat)}")
        Intent.Sweep -> IntentText(Icon.SWEEP, "Strikes everyone")
        Intent.Harden -> IntentText(Icon.STONE, "Turns to stone", "Attacks count half, breaking counts double.")
        is Intent.Heavy -> IntentText(Icon.CLAW, "Charges. Which side?")
    }

    fun line(event: FightEvent): LogLine = when (event) {
        is FightEvent.Hit ->
            if (event.critical) LogLine(Icon.ATTACK, "${who(event.seat)} hit, critical", "${event.damage}", Tone.SPECIAL, 3)
            else LogLine(Icon.ATTACK, "${who(event.seat)} hit", "${event.damage}")
        is FightEvent.StanceHit -> LogLine(Icon.BREAK, "${who(event.seat)} pushed its stance", "${event.damage}")
        is FightEvent.StanceBroken -> LogLine(Icon.BREAK, "Stance broken, hits count more", tone = Tone.SPECIAL, weight = 3)
        is FightEvent.Healed -> LogLine(Icon.POTION, "${who(event.seat)} drank a remedy", "+${event.amount}", Tone.GOOD)
        is FightEvent.Struck ->
            if (event.guarded) LogLine(Icon.GUARD, "${who(event.seat)} guarded", "\u2212${event.damage}")
            else LogLine(Icon.CLAW, "$enemy hit ${whom(event.seat)}", "\u2212${event.damage}", Tone.HURT, 2)
        is FightEvent.BracedRight -> LogLine(Icon.GUARD, "${who(event.seat)} braced well", "\u2212${event.damage}", Tone.GOOD, 2)
        is FightEvent.BracedWrong -> LogLine(Icon.CLAW, "${who(event.seat)} braced wrong, it came from ${side(event.direction)}", "\u2212${event.damage}", Tone.HURT, 3)
        FightEvent.EnemyHardened -> LogLine(Icon.STONE, "$enemy waited in its stone hide")
        FightEvent.EnemyStunned -> LogLine(Icon.BREAK, "$enemy stumbled and lost its move", weight = 2)
        is FightEvent.Fell -> LogLine(Icon.FALLEN, "${who(event.seat)} fell", tone = Tone.HURT, weight = 4)
        is FightEvent.Ended -> LogLine(Icon.CHECK, outcome(event.outcome), weight = 0)
    }

    fun outcome(outcome: Outcome): String = when (outcome) {
        Outcome.WON -> "The boar trots back into the forest."
        Outcome.LOST -> "The boar won this time."
        Outcome.ENEMY_LEFT -> "The boar lost interest and left."
        Outcome.ONGOING -> ""
    }

    private fun side(direction: Direction) = when (direction) {
        Direction.ABOVE -> "above"
        Direction.LEFT -> "the left"
        Direction.RIGHT -> "the right"
    }
}
