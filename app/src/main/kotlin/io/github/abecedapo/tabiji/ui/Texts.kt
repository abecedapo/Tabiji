package io.github.abecedapo.tabiji.ui

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Direction
import io.github.abecedapo.tabiji.rules.FightEvent
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Outcome

/** The Japanese word on one phone and its meaning on the other. */
val Direction.japanese: String
    get() = when (this) {
        Direction.LEFT -> "ひだり"
        Direction.RIGHT -> "みぎ"
        Direction.ABOVE -> "うえ"
    }

val Direction.english: String
    get() = when (this) {
        Direction.LEFT -> "left"
        Direction.RIGHT -> "right"
        Direction.ABOVE -> "above"
    }

data class ChoiceText(val label: String, val note: String?)

fun Choice.text(potions: Int): ChoiceText = when (this) {
    Choice.ATTACK -> ChoiceText("Attack", "Deal damage")
    Choice.BREAK -> ChoiceText("Break stance", "Can stop its move")
    Choice.GUARD -> ChoiceText("Guard", "Take less damage")
    Choice.POTION -> ChoiceText("Potion", "$potions left")
    Choice.BRACE_LEFT -> ChoiceText("Left", null)
    Choice.BRACE_RIGHT -> ChoiceText("Right", null)
    Choice.BRACE_ABOVE -> ChoiceText("Above", null)
}

/** Writes the log from one player's point of view. */
class Teller(private val mySeat: Int, private val names: Map<Int, String>) {
    private fun me(seat: Int) = seat == mySeat
    private fun who(seat: Int) = if (me(seat)) "You" else names[seat] ?: "Your friend"
    private fun whom(seat: Int) = if (me(seat)) "you" else names[seat] ?: "your friend"

    fun intent(intent: Intent): String = when (intent) {
        is Intent.Strike -> "The boar lowers its head and stares at ${whom(intent.seat)}."
        Intent.Sweep -> "The boar turns sideways. It will sweep everyone."
        Intent.Harden -> "Its hide turns to stone. Attacks do half damage, but breaking its stance counts double."
        is Intent.Heavy -> "The boar charges. Brace on the correct side."
    }

    fun event(event: FightEvent): String = when (event) {
        is FightEvent.Hit -> "${who(event.seat)} hit the boar for ${event.damage}${if (event.critical) ", a critical hit" else ""}."
        is FightEvent.StanceHit -> "${who(event.seat)} pushed its stance back by ${event.damage}."
        is FightEvent.StanceBroken -> "Its stance broke. Attacks do more damage now and next round."
        is FightEvent.Healed -> "${who(event.seat)} recovered ${event.amount} health."
        is FightEvent.Struck ->
            if (event.guarded) "${who(event.seat)} guarded and took ${event.damage}." else "The boar hit ${whom(event.seat)} for ${event.damage}."
        is FightEvent.BracedRight -> "${who(event.seat)} braced on the correct side and took only ${event.damage}."
        is FightEvent.BracedWrong ->
            "${who(event.seat)} braced on the wrong side and took ${event.damage}. It came from ${side(event.direction)}."
        FightEvent.EnemyHardened -> "The boar stands still behind its stone hide."
        FightEvent.EnemyStunned -> "The boar stumbles and loses its move."
        is FightEvent.Fell -> if (me(event.seat)) "You fell." else "${who(event.seat)} fell."
        is FightEvent.Ended -> outcome(event.outcome)
    }

    fun outcome(outcome: Outcome): String = when (outcome) {
        Outcome.WON -> "The boar gives up and trots back into the forest."
        Outcome.LOST -> "The boar won this time."
        Outcome.ENEMY_LEFT -> "The boar lost interest and left."
        Outcome.ONGOING -> ""
    }

    private fun side(direction: Direction) = if (direction == Direction.ABOVE) "above" else "the ${direction.english}"
}
