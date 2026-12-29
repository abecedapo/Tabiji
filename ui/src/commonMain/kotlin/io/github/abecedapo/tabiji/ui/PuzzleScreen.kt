package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.PuzzleRun
import io.github.abecedapo.tabiji.learn.Crossing
import io.github.abecedapo.tabiji.learn.CrossingTurn
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.world.appearance

/** Three signs and one right way. Alone you see everything, together each of you sees one half. */
@Composable
fun PuzzleScreen(state: GameState, controller: Controller, keys: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val run = state.puzzle ?: return@BoxWithConstraints
    val c = LocalColours.current
    val wide = maxWidth >= WideFrom
    val picture = if (wide) maxHeight * 0.44f else minOf(maxHeight * 0.30f, maxWidth * 0.62f)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = if (wide) 720.dp else TextWidth)) {
            TopLine(run.puzzle.name, controller::leaveFight) {
                if (!run.state.over) Label("${minOf(run.state.seen.distinct().size, Crossing.LENGTH)} of ${Crossing.LENGTH}" + if (run.state.seen.size > Crossing.LENGTH) ", once more" else "", style = Type.small, colour = c.quiet)
            }
        }
        if (picture >= 90.dp) Scene(state, run, controller, Modifier.fillMaxWidth().height(picture))
        Column(
            Modifier.weight(1f).widthIn(max = if (wide) 720.dp else TextWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.wide),
            Arrangement.spacedBy(Space.normal),
        ) {
            Troubles(run)
            if (run.table != null && state.friend.letter?.callsTo != null) FriendCalls(state, controller)
            run.turns.lastOrNull()?.let { Last(it, run, controller) } ?: Label(run.puzzle.text, colour = c.quiet)
            if (run.state.over) Won(state, run, controller) else Fork(run, controller, keys)
        }
    }
}

@Composable
private fun Scene(state: GameState, run: PuzzleRun, controller: Controller, modifier: Modifier) {
    val art = LocalArt.current
    val content = LocalContent.current
    val looks = run.table?.members?.sortedBy { it.seat }?.mapNotNull { it.fighter?.appearance } ?: listOfNotNull(state.hero?.appearance)
    val figures = remember(art, looks) { looks.map { art.figure(it, content) } }
    PlacePicture(
        run.puzzle.scene, run.puzzle.name, modifier, top = 60f, dim = LocalColours.current.dark, light = state.now.part.light,
        actors = { view ->
            if (run.puzzle.scene == "reeds") {
                // They stand in the boat, so the boat is drawn last and hides their feet.
                val x = view.centre
                figures.mapIndexed { i, f -> Actor("", if (figures.size == 1) x - 6f else x - 52f + 84f * i, 424f, PEOPLE, contact = 0f, figure = f) } + Actor("boat", x, 440f, 1.75f)
            } else figures.mapIndexed { i, f -> Actor("", view.centre - 40f - 100f * i, 412f, PEOPLE, lean = -16f, figure = f) } +
                if (run.puzzle.scene != "market") emptyList() else listOf(Actor("crate", view.centre + 70f, 414f, 1.15f, contact = 0.9f), Actor("crate", view.centre + 146f, 410f, 1.3f, contact = 0.9f))
        },
    )
}

private const val PEOPLE = 1.42f

/** How the last sign turned out, with what it says. A mistake explains both words. */
@Composable
private fun Last(turn: CrossingTurn, run: PuzzleRun, controller: Controller) {
    val c = LocalColours.current
    if (turn.junction.meaning != null) return Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small)) {
        IconMark(if (turn.good) Icon.CHECK else Icon.AGAIN, if (turn.good) c.party else c.warning)
        Column {
            Label(if (turn.good) "Right." else run.puzzle.slip, style = Type.strong)
            if (!turn.good) Label("This would have been the line:", style = Type.small, colour = c.quiet)
            Phrase(turn.junction.target, Type.strong, c.text)
            Label(turn.junction.meaning.orEmpty(), colour = c.quiet)
        }
    }
    val target = controller.word(turn.junction.target)
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small)) {
        IconMark(if (turn.good) Icon.CHECK else Icon.AGAIN, if (turn.good) c.party else c.warning)
        Column {
            if (turn.good) Label("Right. $target.", style = Type.strong)
            else {
                Label(run.puzzle.slip, style = Type.strong)
                turn.junction.signs.getOrNull(turn.chosen)?.let { Label("That sign said ${controller.word(it)}. The right one was $target.") }
            }
        }
    }
}

/** For example: もり is mori, forest */
private fun Controller.word(kana: String) = "$kana, ${Kana.romaji(kana)}: ${desk.teacher.lessons.words[kana]?.meaning?.replaceFirstChar { it.lowercase() }}"

@Composable
private fun Fork(run: PuzzleRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val junction = run.state.junction
    val friend = run.table?.members?.firstOrNull { it.seat != run.seat }?.name ?: "your friend"
    val sound = Kana.romaji(junction.target)
    val meaning = controller.desk.teacher.lessons.words[junction.target]?.meaning.orEmpty()
    /** On old stones stand whole sentences, and this is what the right one means. */
    val sentence = junction.meaning
    if (run.guides) Panel(special = true) {
        Label(if (run.table == null) run.puzzle.ask else "Tell $friend: ${run.puzzle.ask.replaceFirstChar { it.lowercase() }}", style = Type.small, colour = c.quiet)
        if (sentence != null) {
            Label(sentence, style = Type.heading)
            if (run.table != null) {
                Phrase(junction.target, Type.strong, c.special)
                Mark(Icon.TALK, "Say it in Japanese, or only what it means")
            }
        } else {
            Label(sound, style = Type.title)
            Label(meaning, style = Type.strong)
        }
        if (run.table != null && sentence == null) {
            // Who can read it as well sees how it is written and can describe the signs.
            if (!LocalSounds.current(junction.target)) Label(junction.target, style = Type.word, colour = c.special)
            Mark(Icon.EYE, "Only $friend sees the signs")
        }
    }
    if (!run.reads) return Label("$friend is looking for it.", colour = c.quiet)
    if (run.table != null) Row(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalAlignment = Alignment.CenterVertically) {
        IconMark(Icon.TALK, c.special)
        Label(if (sentence != null) "Ask $friend what it has to say, then choose the line." else "Ask $friend for the word, then choose its sign.", style = Type.strong, colour = c.special)
    }
    val mine = run.table?.myMove?.toIntOrNull()
    BoxWithConstraints {
        val row = maxWidth >= 600.dp && sentence == null
        val signs: @Composable (Modifier) -> Unit = { m ->
            junction.signs.forEachIndexed { i, sign ->
                Action("", { controller.follow(i) }, m.heightIn(min = 64.dp), enabled = mine == null || mine == i, chosen = mine == i, word = sign, key = if (keys) "${i + 1}" else null, read = sentence == null)
            }
        }
        if (row) Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { signs(Modifier.weight(1f).fillMaxHeight()) }
        else Column(verticalArrangement = Arrangement.spacedBy(Space.small)) { signs(Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Won(state: GameState, run: PuzzleRun, controller: Controller) {
    val c = LocalColours.current
    val content = LocalContent.current
    Label(run.puzzle.won, style = Type.heading, colour = c.party)
    Label(if (run.state.slips == 0) "Without a single mistake." else if (run.state.slips == 1) "With one mistake, so there are no extra coins this time." else "With ${run.state.slips} mistakes, so there are no extra coins this time.")
    state.spoils.forEach { Happened(it.line(content)) }
    Action("Go on", controller::leaveFight, Modifier.fillMaxWidth(), Emphasis.MAIN)
}

@Composable
private fun Troubles(run: PuzzleRun) {
    val c = LocalColours.current
    val table = run.table ?: return
    val away = table.members.firstOrNull { it.seat != run.seat && it.idleSeconds >= 12 }
    when (table.trouble) {
        Trouble.GONE -> Mark(Icon.AWAY, "This puzzle no longer exists on the server.", colour = c.error)
        Trouble.DISAGREEMENT -> Mark(Icon.AWAY, "The two devices disagree. Please report it.", colour = c.error)
        Trouble.RECONNECTING -> Mark(Icon.AWAY, "No connection. Your choice is saved.", colour = c.warning)
        Trouble.NONE -> if (away != null && !run.state.over) Mark(Icon.AWAY, "${away.name} is away. You can wait, or leave and read alone.", colour = c.warning)
    }
}
