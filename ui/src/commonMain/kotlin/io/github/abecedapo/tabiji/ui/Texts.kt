package io.github.abecedapo.tabiji.ui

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

/** What one can do in a duel, and what Japanese adds to a fight. */
fun Choice.text(potions: Int): ChoiceText = when (this) {
    Choice.ATTACK -> ChoiceText("Attack", Icon.ATTACK, "Deal damage")
    Choice.BREAK -> ChoiceText("Break", Icon.BREAK, "Lower its stance")
    Choice.GUARD -> ChoiceText("Guard", Icon.GUARD, "Take less damage")
    Choice.POTION -> ChoiceText("Remedy $potions", Icon.POTION, "Recover health")
    Choice.BRACE_LEFT -> ChoiceText("Left", Icon.LEFT, null)
    Choice.BRACE_RIGHT -> ChoiceText("Right", Icon.RIGHT, null)
    Choice.BRACE_ABOVE -> ChoiceText("Above", Icon.ABOVE, null)
    Choice.WORD -> ChoiceText("Word strike", Icon.TALK, "Every right answer hits a little harder")
    Choice.SHIELD -> ChoiceText("Particle shield", Icon.GUARD, "A blow that you block does nothing at all")
    Choice.COUNTER -> ChoiceText("Reading counter", Icon.AGAIN, "When you block a blow, you hit back")
    Choice.SPELL -> ChoiceText("Spoken spell", Icon.STAR, "Every fourth right answer in a row hits twice as hard, and nothing stops it")
}

enum class Tone { PLAIN, SPECIAL, HURT, GOOD }

/** One line of the history: an icon, a few words and a number. */
class LogLine(val icon: Icon, val text: String, val value: String? = null, val tone: Tone = Tone.PLAIN, val weight: Int = 1)

/** Puts the fight into words from one player's point of view. */
class Teller(private val mySeat: Int, private val names: Map<Int, String>, private val foe: Foe) {
    private val enemy = foe.short
    private fun me(seat: Int) = seat == mySeat
    private fun who(seat: Int) = if (me(seat)) "You" else names[seat] ?: "Your friend"
    private fun whom(seat: Int) = if (me(seat)) "you" else names[seat] ?: "your friend"

    /** Whose turn it is and what happens in it, in a few words. */
    fun turn(fight: FightState): String = when (val i = fight.intent) {
        is Intent.Yours -> "Your turn"
        is Intent.Strike -> "$enemy " + when (fight.breed.id) { "wolf" -> "jumps at"; "spider" -> "shoots its thread at"; "octopus" -> "grabs at"; "bats" -> "bite at"; "eel" -> "bites at"; "oni" -> "swings its club at"; "regent" -> if (fight.breed.feeds > 0) "reaches for" else "strikes"; else -> "strikes" } + " " + whom(i.seat)
        Intent.Sweep -> "$enemy " + (if (fight.breed.soft < 100) "rolls over" else if (foe.id == "bats") "swoop at" else "strikes") + if (names.size > 1) " everyone" else " you"
        Intent.Seal -> when (fight.breed.id) { "mask" -> "It writes a sign in the air"; "regent" -> "A sign burns between her hands"; "dragon" -> "Its breath draws a sign"; else -> "A sign burns on its chest" }
        is Intent.Heavy -> "$enemy ${if (foe.id == "bats") "gather" else "gathers"} for a heavy blow"
    }

    /** What is different right now, or null. Never more than one thing. */
    fun note(fight: FightState): String? = fight.breed.let { breed ->
        val open = fight.enemy.openRounds > 0
        when {
            !fight.yours -> null
            fight.fighters[mySeat].tied -> "Your arms are tied. A right answer tears them free."
            fight.small -> when (breed.id) {
                "kappa" -> "It hides in its shell. A right answer is a bow, and it has to bow back."
                "soldier" -> "He stands at attention. A right answer is a salute, and he has to salute back."
                "eel" -> "It curls up and hums. A wrong answer brings you a shock."
                "dragon" -> "It glows. A wrong answer burns you."
                else -> if (breed.id == "boar" || breed.id == "lion") "It has turned to stone. Hits do half." else "It makes itself small. Hits do half."
            }
            open -> "It is off balance. Hits land harder."
            breed.soft < 100 -> "Blades sink in. Answer right until it loses its balance."
            fight.faded -> if (breed.id == "regent") "It is dark, and hits do half. Only a spell reaches her." else "It is hardly there, and hits do half. Only a spell reaches it."
            fight.unfolded -> "It has opened like a roof, and hits slide off. It loses its balance faster."
            breed.chips > 0 && fight.enemy.defense > 0 -> when (breed.id) { "lion" -> "Its skin is stone. Every right answer takes a piece away."; "soldier" -> "His shield holds. Every right answer takes a piece away."; else -> "Its plates hold. Every right answer breaks one off." }
            fight.raging -> "It rages. Heavy blows come more often."
            else -> null
        }
    }

    fun line(event: FightEvent): LogLine = when (event) {
        is FightEvent.Hit ->
            if (event.spell) LogLine(Icon.STAR, "A spell: ${whom(event.seat)} hit twice as hard", "${event.damage}", Tone.SPECIAL, 3)
            else if (event.weak) LogLine(Icon.ATTACK, "${who(event.seat)} hardly hit", "${event.damage}")
            else if (event.critical) LogLine(Icon.ATTACK, "${who(event.seat)} hit, critical", "${event.damage}", Tone.SPECIAL, 2)
            else LogLine(Icon.ATTACK, "${who(event.seat)} hit", "${event.damage}")
        is FightEvent.StanceBroken -> LogLine(Icon.BREAK, "$enemy lost ${if (foe.id == "bats") "their" else "its"} balance and ${if (foe.id == "bats") "miss" else "misses"} a turn", tone = Tone.SPECIAL, weight = 3)
        is FightEvent.Healed -> LogLine(Icon.POTION, "${who(event.seat)} drank a remedy", "+${event.amount}", Tone.GOOD, 2)
        is FightEvent.Struck ->
            if (event.half) LogLine(Icon.GUARD, "${who(event.seat)} blocked half of it", "\u2212${event.damage}", Tone.HURT, 2)
            else LogLine(Icon.CLAW, "$enemy hit ${whom(event.seat)}", "\u2212${event.damage}", Tone.HURT, 2)
        is FightEvent.Blocked -> LogLine(Icon.GUARD, "${who(event.seat)} blocked the blow", if (event.damage > 0) "\u2212${event.damage}" else null, Tone.GOOD, 2)
        is FightEvent.Returned -> LogLine(Icon.GUARD, "${who(event.seat)} hit back", "${event.damage}", Tone.SPECIAL, 3)
        is FightEvent.Tied -> LogLine(Icon.LOCK, if (me(event.seat)) "Your arms are tied" else "${who(event.seat)} is tied", tone = Tone.HURT, weight = 3)
        is FightEvent.Freed -> LogLine(Icon.LOCK, "${who(event.seat)} tore free", tone = Tone.GOOD, weight = 3)
        FightEvent.Enraged -> LogLine(Icon.CLAW, "$enemy begins to rage", tone = Tone.HURT, weight = 4)
        is FightEvent.Scattered -> LogLine(Icon.GUARD, if (foe.id == "bats") "$enemy scatter. Now hit" else "$enemy stumbles into its own wind. Now hit", tone = Tone.SPECIAL, weight = 3)
        is FightEvent.Fed -> LogLine(Icon.CLAW, "$enemy drank from the wound", "+${event.amount}", Tone.HURT, 3)
        is FightEvent.Chipped -> LogLine(Icon.BREAK, when (foe.id) { "lion" -> "piece of stone"; "soldier" -> "piece of the shield"; else -> "plate" }.let { if (event.defense > 0) "A $it broke off" else "The last $it broke off" }, tone = Tone.SPECIAL, weight = if (event.defense > 0) 2 else 3)
        is FightEvent.Spared -> LogLine(Icon.HEART, "Second wind: ${whom(event.seat)} ${if (me(event.seat)) "stay" else "stays"} up with 1 health", tone = Tone.SPECIAL, weight = 4)
        is FightEvent.Changed -> LogLine(
            Icon.STAR,
            when (foe.id) {
                "regent" -> if (event.phase == 2) "The lanterns go out. Every second time your blade finds only darkness" else "She takes off her crown. She hits harder now, and every wound gives her strength back"
                "dragon" -> if (event.phase == 2) "It draws the fire back in. When it glows, a wrong answer burns" else "It burns. Heavy blows come more often, and nothing much protects it now"
                else -> if (event.phase == 2) "It lifts its head. From now on it also writes signs" else "The clay cracks. It hits harder, and nothing protects it now"
            }, tone = Tone.SPECIAL, weight = 5)
        is FightEvent.Bowed -> LogLine(Icon.STAR, if (foe.id == "soldier") "He has to salute back, and his cover is open" else "It has to bow as well, and its water runs out", tone = Tone.SPECIAL, weight = 4)
        is FightEvent.Shocked -> LogLine(Icon.FIRE, if (foe.id == "dragon") "Its glow burned ${whom(event.seat)}" else "${who(event.seat)} got a shock", "\u2212${event.damage}", Tone.HURT, 3)
        is FightEvent.Mended -> LogLine(Icon.HEART, "$enemy got its strength back", "+${event.amount}", Tone.HURT, 3)
        is FightEvent.Fell -> LogLine(Icon.FALLEN, if (me(event.seat)) "You fell" else "${who(event.seat)} fell", tone = Tone.HURT, weight = 5)
        is FightEvent.Ended -> LogLine(Icon.FLAG, outcome(event.outcome), weight = 0)
    }

    fun outcome(outcome: Outcome): String = when (outcome) {
        Outcome.WON -> foe.won
        Outcome.LOST -> "${named(foe)} won this time."
        Outcome.ENEMY_LEFT -> "${named(foe)} lost interest and left."
        Outcome.ONGOING -> ""
    }

    private fun named(foe: Foe) = if (foe.short.startsWith("The ")) foe.short else "The ${foe.short.lowercase()}"
}
