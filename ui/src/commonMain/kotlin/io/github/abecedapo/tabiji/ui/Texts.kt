package io.github.abecedapo.tabiji.ui

import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Direction
import io.github.abecedapo.tabiji.rules.FightEvent
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.world.Foe

/** The Japanese word on one screen and its meaning on the other. */
val Direction.japanese: String
    get() = when (this) {
        Direction.LEFT -> "ひだり"
        Direction.RIGHT -> "みぎ"
        Direction.ABOVE -> "うえ"
    }

/**
 * What the friend calls out. Some enemies make it longer: the sentence then also says where the blow does
 * not come from, so its end has to be read as well.
 */
val Intent.Heavy.call: String
    get() = not?.let { n ->
        val yes = "${direction.japanese}だ。"
        val no = "${n.japanese}じゃない。"
        if (notFirst) no + yes else yes + no
    } ?: direction.japanese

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
class Teller(private val mySeat: Int, private val names: Map<Int, String>, private val foe: Foe) {
    private val enemy = foe.short
    private val breed = Breed.of(foe.breed)
    private fun me(seat: Int) = seat == mySeat
    private fun who(seat: Int) = if (me(seat)) "You" else names[seat] ?: "Your friend"
    private fun whom(seat: Int) = if (me(seat)) "you" else names[seat] ?: "your friend"

    fun intent(intent: Intent): IntentText = when (intent) {
        is Intent.Strike -> IntentText(
            Icon.CLAW, (if (breed.bites > 1) "Jumps at " else if (breed.ties) "Shoots its thread at " else "Strikes ") + whom(intent.seat),
            if (breed.trips > 0) "Whoever guards hits back." else if (breed.ties) "Without a guard your arms get tied." else null,
        )
        Intent.Sweep -> IntentText(Icon.SWEEP, if (breed.soft < 100) "Rolls over everyone" else "Strikes everyone")
        Intent.Harden -> IntentText(Icon.STONE, if (foe.id == "boar") "Turns to stone" else "Makes itself small", "Attacks count half, breaking counts double.")
        is Intent.Heavy -> IntentText(Icon.CLAW, "Charges. Which side?")
    }

    /** What the body of this enemy does right now, if it matters. */
    fun body(fight: FightState): String? =
        if (breed.soft < 100 && fight.enemy.openRounds == 0) "Blades sink in and do little, until its stance is broken." else if (fight.raging) "It rages. Every second blow is a heavy one." else null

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
        is FightEvent.Tripped -> LogLine(Icon.GUARD, "${who(event.seat)} hit back", "${event.damage}", Tone.SPECIAL, 3)
        is FightEvent.Tied -> LogLine(Icon.LOCK, if (me(event.seat)) "Your arms are tied" else "${who(event.seat)} is tied", tone = Tone.HURT, weight = 3)
        FightEvent.Enraged -> LogLine(Icon.CLAW, "$enemy begins to rage", tone = Tone.HURT, weight = 4)
        FightEvent.EnemyHardened -> LogLine(Icon.STONE, if (foe.id == "boar") "$enemy waited in its stone hide" else "$enemy waited")
        FightEvent.EnemyStunned -> LogLine(Icon.BREAK, "$enemy stumbled and lost its move", weight = 2)
        is FightEvent.Fell -> LogLine(Icon.FALLEN, "${who(event.seat)} fell", tone = Tone.HURT, weight = 4)
        is FightEvent.Ended -> LogLine(Icon.CHECK, outcome(event.outcome), weight = 0)
    }

    fun outcome(outcome: Outcome): String = when (outcome) {
        Outcome.WON -> foe.won
        Outcome.LOST -> "${named(foe)} won this time."
        Outcome.ENEMY_LEFT -> "${named(foe)} lost interest and left."
        Outcome.ONGOING -> ""
    }

    private fun named(foe: Foe) = if (foe.short.startsWith("The ")) foe.short else "The ${foe.short.lowercase()}"

    private fun side(direction: Direction) = when (direction) {
        Direction.ABOVE -> "above"
        Direction.LEFT -> "the left"
        Direction.RIGHT -> "the right"
    }
}
