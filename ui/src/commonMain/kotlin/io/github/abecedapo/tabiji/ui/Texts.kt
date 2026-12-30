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
    Choice.WORD -> ChoiceText("Word", Icon.TALK, "Know a word, and your hit is 40 % harder")
    Choice.SHIELD -> ChoiceText("Shield", Icon.GUARD, "Fill the gap in a sentence, and the blow does nothing")
    Choice.COUNTER -> ChoiceText("Counter", Icon.AGAIN, "Understand a sentence, guard and hit back")
    Choice.SPELL -> ChoiceText("Spell", Icon.STAR, "Put a sentence together. It hits twice as hard and nothing stops it")
}

/** The full name of a Japanese skill. */
val Choice.title: String
    get() = when (this) { Choice.WORD -> "Word strike"; Choice.SHIELD -> "Particle shield"; Choice.COUNTER -> "Reading counter"; Choice.SPELL -> "Spoken spell"; else -> name.lowercase().replaceFirstChar { it.uppercase() } }

const val STANCE_HELP = "Break its stance down to zero and it loses its move."

enum class Tone { PLAIN, SPECIAL, HURT, GOOD }

/** One line of the history: an icon, a few words and a number. */
class LogLine(val icon: Icon, val text: String, val value: String? = null, val tone: Tone = Tone.PLAIN, val weight: Int = 1)

/** What the enemy does next. The [note] says only what the screen does not show elsewhere. */
class IntentText(val icon: Icon, val text: String, val note: String? = null)

/** Puts the fight into words from one player's point of view. */
class Teller(private val mySeat: Int, private val names: Map<Int, String>, private val foe: Foe) {
    private val enemy = foe.short
    private fun me(seat: Int) = seat == mySeat
    private fun who(seat: Int) = if (me(seat)) "You" else names[seat] ?: "Your friend"
    private fun whom(seat: Int) = if (me(seat)) "you" else names[seat] ?: "your friend"

    /** The [breed] is how it fights right now, because some change on the way. */
    fun intent(intent: Intent, breed: Breed = Breed.of(foe.breed)): IntentText = when (intent) {
        is Intent.Strike -> IntentText(
            Icon.CLAW, (when (breed.id) { "wolf" -> "Jumps at "; "spider" -> "Shoots its thread at "; "octopus" -> "Grabs at "; "bats", "eel" -> "Bites at "; "oni" -> "Swings its club at "; "regent" -> if (breed.feeds > 0) "Reaches for " else "Strikes "; else -> "Strikes " }) + whom(intent.seat) + if (intent.written) ", with a sign on the blow" else "",
            if (intent.written && me(intent.seat)) "Read the sign, and only half of what a guard lets through is left. It costs no focus."
            else if (breed.trips > 0) "Whoever guards hits back." else if (breed.ties) "Without a guard your arms get tied." else if (breed.scatters) "It drinks from the wound. A guard scatters it." else if (breed.feeds > 0) "Every wound gives her strength back. A guard gives her nothing." else null,
        )
        Intent.Sweep -> IntentText(Icon.SWEEP, if (breed.soft < 100) "Rolls over everyone" else "Strikes everyone")
        Intent.Harden -> when (breed.id) {
            "kappa" -> IntentText(Icon.STONE, "Hides in its shell", "It drinks from its bowl. Whoever guards now bows, and it has to bow back.")
            "soldier" -> IntentText(Icon.HERO, "Stands at attention", "Whoever guards now salutes, and he has to salute back.")
            "eel" -> IntentText(Icon.FIRE, "Curls up and hums", "Whoever touches it now gets a shock. Breaking counts double, and a whole sentence reaches it.")
            "dragon" -> IntentText(Icon.FIRE, "Begins to glow", "Whoever touches it now gets burned. Breaking counts double, and a whole sentence reaches it.")
            else -> IntentText(Icon.STONE, if (breed.id == "boar" || breed.id == "lion") "Turns to stone" else "Makes itself small", "Attacks count half, breaking counts double.")
        }
        Intent.Seal -> IntentText(Icon.STAR, when (breed.id) { "mask" -> "Writes a sign in the air"; "regent" -> "A sign burns between her hands"; "dragon" -> "Its breath draws a sign"; else -> "A sign burns on its chest" }, "Read it, and most of the blow is gone. It costs no focus.")
        is Intent.Heavy -> IntentText(Icon.CLAW, "Charges. Which side?")
    }

    /** What the body of this enemy does right now, if it matters. */
    fun body(fight: FightState): String? = fight.breed.let { breed ->
        if (breed.soft < 100 && fight.enemy.openRounds == 0) "Blades sink in and do little, until its stance is broken." 
        else if (fight.faded) when (breed.id) { "mask" -> "Nobody is behind the mask in this round. Only a spoken spell reaches it."; "regent" -> "It is dark, and she is not where you hit. Only a spoken spell reaches her."; else -> "It has no body in this round. Only a spoken spell reaches it." }
        else if (breed.folds && fight.unfolded) "It has opened. Blows slide off, and breaking counts double."
        else if (breed.chips > 0 && fight.enemy.defense > 0) when (breed.id) { "lion" -> "Its skin is stone. Every break takes a piece away for good."; "soldier" -> "His shield holds. Every break takes a piece away for good."; else -> "Its plates hold. Every break takes one away for good." }
        else if (breed.scatters && fight.enemy.openRounds > 0) "They are scattered. Every hit lands harder."
        else if (breed.stumbles && fight.enemy.openRounds > 0) "It fell into its own wind. Every hit lands harder."
        else if (fight.raging) "It rages. Every second blow is a heavy one." else null
    }

    fun line(event: FightEvent): LogLine = when (event) {
        is FightEvent.Hit ->
            if (event.by != Choice.ATTACK) LogLine(event.by.text(0).icon, "${who(event.seat)} " + when (event.by) { Choice.WORD -> "hit with a word"; Choice.SPELL -> "spoke, and it landed"; else -> "read it and hit back" } + if (event.critical) ", critical" else "", "${event.damage}", Tone.SPECIAL, 3)
            else if (event.critical) LogLine(Icon.ATTACK, "${who(event.seat)} hit, critical", "${event.damage}", Tone.SPECIAL, 3)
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
        is FightEvent.Missed -> LogLine(Icon.FALLEN, "${who(event.seat)} hit nothing but air", tone = Tone.HURT, weight = 2)
        is FightEvent.Scattered -> LogLine(Icon.GUARD, if (foe.id == "bats") "$enemy scatter. Now hit" else "$enemy stumbles into its own wind. Now hit", tone = Tone.SPECIAL, weight = 3)
        is FightEvent.Fed -> LogLine(Icon.CLAW, "$enemy drank from the wound", "+${event.amount}", Tone.HURT, 2)
        is FightEvent.Chipped -> LogLine(Icon.BREAK, when (foe.id) { "lion" -> "piece of stone"; "soldier" -> "piece of the shield"; else -> "plate" }.let { if (event.defense > 0) "A $it broke off" else "The last $it broke off" }, tone = Tone.SPECIAL, weight = 3)
        is FightEvent.Shielded -> LogLine(Icon.GUARD, "${if (me(event.seat)) "Your" else "${who(event.seat)}'s"} words took the whole blow", tone = Tone.GOOD, weight = 3)
        is FightEvent.Read -> LogLine(Icon.EYE, "${who(event.seat)} read the sign in time", "\u2212${event.damage}", Tone.GOOD, 3)
        is FightEvent.Spared -> LogLine(Icon.HEART, "Second wind: ${whom(event.seat)} ${if (me(event.seat)) "stay" else "stays"} up with 1 health", tone = Tone.SPECIAL, weight = 4)
        is FightEvent.Changed -> LogLine(
            Icon.STAR,
            when (foe.id) {
                "regent" -> if (event.phase == 2) "The lanterns go out. Every second round your blade finds only darkness" else "She takes off her crown. She hits harder now, and every wound gives her strength back"
                "dragon" -> if (event.phase == 2) "It draws the fire back in. When it glows, do not touch it" else "It burns. The heavy blows come more often, and nothing much protects it now"
                else -> if (event.phase == 2) "It lifts its head. From now on it also writes signs" else "The clay cracks. It hits harder, and nothing protects it now"
            }, tone = Tone.SPECIAL, weight = 4)
        is FightEvent.Bowed -> LogLine(Icon.STAR, if (foe.id == "soldier") "${who(event.seat)} raised the guard, and he salutes back. His cover is open" else if (me(event.seat)) "You bow, and it has to bow as well. Its water runs out" else "${who(event.seat)} bows, and it has to bow as well. Its water runs out", tone = Tone.SPECIAL, weight = 4)
        is FightEvent.Shocked -> LogLine(Icon.FIRE, "${who(event.seat)} touched it and got ${if (foe.id == "dragon") "burned" else "a shock"}", "\u2212${event.damage}", Tone.HURT, 3)
        is FightEvent.Mended -> LogLine(Icon.HEART, if (foe.id == "dragon") "The glow heals it" else "The water in its bowl heals it", "+${event.amount}", Tone.HURT, 3)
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
