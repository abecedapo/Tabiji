package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Direction
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.Trouble

/** The same screen shows a practice fight and a shared one. */
data class FightView(
    val fight: FightState,
    val results: List<RoundResult>,
    val mySeat: Int,
    val names: Map<Int, String>,
    val idle: Map<Int, Int>,
    val myChoice: Choice?,
    val waitingFor: List<Int>,
    val autoGuardIn: Int?,
    val trouble: Trouble,
    val shared: Boolean,
)

fun GameState.fightView(): FightView? {
    practice?.let {
        return FightView(it.state, it.results, 0, mapOf(0 to "You"), emptyMap(), null, emptyList(), null, Trouble.NONE, shared = false)
    }
    val c = coop ?: return null
    return FightView(
        fight = c.fight,
        results = c.results,
        mySeat = c.info.seat,
        names = c.members.associate { it.seat to it.name },
        idle = c.members.associate { it.seat to it.idleSeconds },
        myChoice = c.myChoice,
        waitingFor = c.waitingFor,
        autoGuardIn = c.autoGuardIn,
        trouble = c.trouble,
        shared = true,
    )
}

private const val IDLE_AFTER = 8

private class Actions(val showKeys: Boolean, val choose: (Choice) -> Unit, val leave: () -> Unit, val again: () -> Unit)

@Composable
fun FightScreen(view: FightView, showKeys: Boolean, onChoose: (Choice) -> Unit, onLeave: () -> Unit, onAgain: () -> Unit) {
    val teller = Teller(view.mySeat, view.names)
    val actions = Actions(showKeys, onChoose, onLeave, onAgain)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 760.dp) {
            Wide(view, teller, actions)
        } else {
            // On short screens or with large text, the clue matters more than the picture.
            Narrow(view, teller, actions, roomy = maxHeight / LocalDensity.current.fontScale >= 620.dp)
        }
    }
}

/** A phone: everything in one column, the choices near the thumb. */
@Composable
private fun Narrow(view: FightView, teller: Teller, actions: Actions, roomy: Boolean) = Column(Modifier.fillMaxSize()) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EnemyLine(view, Modifier.padding(top = 8.dp))
        if (roomy || view.fight.over) Boar(Modifier.fillMaxWidth().height(if (roomy) 170.dp else 110.dp))
        if (view.fight.over) Ending(view, teller) else IntentPanel(view, teller)
        Party(view)
        RoundLog(view.results, teller)
        Spacer(Modifier.height(8.dp))
    }
    Bottom(view, actions, roomy, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
}

/** A computer: the enemy on the left, the party, choices and history on the right. */
@Composable
private fun Wide(view: FightView, teller: Teller, actions: Actions) =
    Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            EnemyLine(view)
            Boar(Modifier.fillMaxWidth().weight(1f))
            if (view.fight.over) Ending(view, teller) else IntentPanel(view, teller)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Party(view)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { RoundLog(view.results, teller) }
            Bottom(view, actions, roomy = true)
        }
    }

@Composable
private fun EnemyLine(view: FightView, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val c = LocalColours.current
    val fight = view.fight
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label("Stone boar", Modifier.weight(1f), Type.heading)
        Label("Round ${fight.round} of ${Fight.LAST_ROUND}", style = Type.small, colour = c.quiet)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Meter("Health", fight.enemy.hp, fight.enemy.maxHp, c.error, Modifier.weight(1f))
        Meter("Stance", fight.enemy.stance, fight.enemy.maxStance, c.warning, Modifier.weight(1f))
    }
}

@Composable
private fun Boar(modifier: Modifier) = Picture("creature.stoneboar", "mossy", "A boar with stone plates on its back", modifier)

@Composable
private fun Party(view: FightView) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    val c = LocalColours.current
    view.fight.fighters.sortedByDescending { it.seat == view.mySeat }.forEach { f ->
        Column(Modifier.weight(1f)) {
            Meter(if (f.seat == view.mySeat) "You" else view.names[f.seat] ?: "Friend", f.hp, f.maxHp, c.positive)
            if (view.shared && !view.fight.over) Label(status(view, f.seat), Modifier.padding(top = 2.dp), Type.small, c.quiet)
        }
    }
}

@Composable
private fun Bottom(view: FightView, actions: Actions, roomy: Boolean, modifier: Modifier = Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TroubleLine(view)
        when {
            view.fight.over -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Action("Back", actions.leave, Modifier.weight(1f))
                if (!view.shared) Action("Fight again", actions.again, Modifier.weight(1f), Emphasis.STRONG)
            }
            view.trouble == Trouble.GONE -> Action("Back", actions.leave, Modifier.fillMaxWidth(), Emphasis.STRONG)
            else -> Choices(view, roomy, actions)
        }
    }

private fun status(view: FightView, seat: Int): String {
    val fighter = view.fight.fighters[seat]
    return when {
        !fighter.standing -> "Fallen"
        seat == view.mySeat && view.myChoice != null -> "Ready"
        seat != view.mySeat && (view.idle[seat] ?: 0) >= IDLE_AFTER -> "Away"
        seat in view.waitingFor -> "Choosing"
        else -> "Ready"
    }
}

@Composable
private fun IntentPanel(view: FightView, teller: Teller) {
    val c = LocalColours.current
    val intent = view.fight.intent
    Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Label(teller.intent(intent), style = Type.strong)
        if (intent !is Intent.Heavy) return@Panel
        val alone = view.fight.activeSeats.size == 1
        val friend = view.names.entries.firstOrNull { it.key != view.mySeat }?.value ?: "Your friend"
        if (alone || intent.wordSeat == view.mySeat) {
            Label(
                intent.direction.japanese,
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                Type.japaneseLarge,
                c.accent,
                TextAlign.Center,
            )
            if (!alone) Label("Only you see this word. $friend sees what it means. Say it out loud.", style = Type.small, colour = c.quiet)
        }
        if (alone || intent.wordSeat != view.mySeat) {
            if (!alone) Label("$friend sees a word. Ask for it, then tell them what it means.", Modifier.padding(top = 4.dp), Type.small, c.quiet)
            // A different order each time, so the word has to be read.
            val order = Direction.entries.let { all -> val turn = ((view.fight.randomState ushr 4) % 3).toInt(); all.drop(turn) + all.take(turn) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                order.forEach {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Label(it.japanese, style = Type.japaneseBody)
                        Label(it.english, style = Type.small, colour = c.quiet)
                    }
                }
            }
        }
    }
}

@Composable
private fun Ending(view: FightView, teller: Teller) {
    val c = LocalColours.current
    val outcome = view.fight.outcome
    Panel {
        Label(
            when (outcome) {
                Outcome.WON -> "Victory in round ${view.fight.round}"
                Outcome.LOST -> "Defeat"
                else -> "No winner"
            },
            style = Type.heading,
            colour = when (outcome) {
                Outcome.WON -> c.positive
                Outcome.LOST -> c.error
                else -> c.text
            },
        )
        Label(teller.outcome(outcome))
        if (view.shared) {
            Label(
                "Result code ${view.fight.checksum().take(4).uppercase()}. Your friend's phone must show the same code.",
                Modifier.padding(top = 8.dp), Type.small, c.quiet,
            )
        }
    }
}

@Composable
private fun RoundLog(results: List<RoundResult>, teller: Teller) {
    if (results.isEmpty()) return
    val c = LocalColours.current
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Show less" else "Show the whole fight") { open = !open }.padding(vertical = 4.dp),
    ) {
        val shown = if (open) results.reversed() else results.takeLast(1)
        shown.forEach { round ->
            Label("Round ${round.round}", Modifier.padding(top = 4.dp), Type.small, c.quiet)
            round.events.forEach { Label(teller.event(it), style = Type.small) }
        }
        if (results.size > 1) Label(if (open) "Show less" else "Show the whole fight", Modifier.padding(top = 6.dp), Type.small, c.primary)
    }
}

@Composable
private fun TroubleLine(view: FightView) {
    val c = LocalColours.current
    val friend = view.names.entries.firstOrNull { it.key != view.mySeat }?.value ?: "Your friend"
    val mine = view.mySeat in view.waitingFor && view.myChoice == null
    val (text, colour) = when {
        view.trouble == Trouble.GONE -> "This fight no longer exists on the server." to c.error
        view.trouble == Trouble.DISAGREEMENT -> "The phones disagree about this fight. Please report it." to c.error
        view.trouble == Trouble.RECONNECTING -> "No connection. Your choice is saved, still trying." to c.warning
        view.fight.over || !view.shared -> return
        view.autoGuardIn == null -> return
        mine -> "$friend is ready. You guard automatically in ${view.autoGuardIn} s." to c.warning
        view.waitingFor.isNotEmpty() -> "Waiting for $friend. Automatic guard in ${view.autoGuardIn} s." to c.quiet
        else -> return
    }
    Label(text, style = Type.small, colour = colour)
}

@Composable
private fun Choices(view: FightView, roomy: Boolean, actions: Actions) {
    val me = view.fight.fighters[view.mySeat]
    val options = Fight.choicesFor(view.fight, view.mySeat)
    if (options.isEmpty()) {
        Label("You fell. Your friend fights on.", Modifier.fillMaxWidth().padding(vertical = 16.dp), colour = LocalColours.current.quiet, align = TextAlign.Center)
        return
    }
    val braces = options.filter { it.braces != null }
    val rest = options - braces.toSet()
    (listOf(braces) + rest.chunked(2)).filter { it.isNotEmpty() }.forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { choice ->
                val text = choice.text(me.potions)
                val picked = view.myChoice == choice
                Action(
                    text = if (actions.showKeys) "${options.indexOf(choice) + 1}  ${text.label}" else text.label,
                    note = if (picked) "Chosen" else text.note.takeIf { roomy || choice == Choice.POTION },
                    onClick = { actions.choose(choice) },
                    modifier = Modifier.weight(1f),
                    emphasis = if (picked || (view.myChoice == null && (choice == Choice.ATTACK || choice.braces != null))) Emphasis.STRONG else Emphasis.NORMAL,
                    enabled = view.myChoice == null || picked,
                )
            }
            if (row.size == 1 && rest.size > 1) Spacer(Modifier.weight(1f))
        }
    }
}
