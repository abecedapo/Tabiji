package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.Figure
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.PlaceView
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Asking
import io.github.abecedapo.tabiji.game.DelveRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Verdict
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Direction
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightEvent
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.session.myChoice
import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Foe
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Place
import io.github.abecedapo.tabiji.world.appearance
import kotlin.math.min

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
    val help: Boolean,
    /** How everyone looks. Without an entry the seat has the drawing of a practice fight. */
    val looks: Map<Int, Appearance> = emptyMap(),
    /** What the finished fight brought. Null in practice, where nothing is at stake. */
    val spoils: List<News>? = null,
    val foe: Foe,
    val place: Place,
    /** A Japanese skill was chosen, and this is its question. */
    val asking: Asking? = null,
    /** How the last answer was. */
    val told: Verdict? = null,
) {
    /** Everybody else, in the middle and at the beginning of a sentence. */
    val others: String get() = if (names.size > 2) "the others" else names.entries.firstOrNull { it.key != mySeat }?.value ?: "your friend"
    val friend: String get() = others.replaceFirstChar { it.uppercase() }

    /** Whoever sees the word of this round. */
    val reader: String get() = names[heavy?.wordSeat] ?: others
    val alone: Boolean get() = fight.activeSeats.size == 1
    private val heavy: Intent.Heavy? get() = fight.intent as? Intent.Heavy

    /** The word that this screen may show. */
    val word: Intent.Heavy? get() = heavy?.takeIf { alone || it.wordSeat == mySeat }

    /** Whether this screen shows what the words mean. */
    val meanings: Boolean get() = heavy != null && (alone || heavy?.wordSeat != mySeat)

    /** Whether the words stand on the buttons. Alone that would be the answer, so only the explanations show it. */
    val spelled: Boolean get() = meanings && (!alone || help)
}

fun GameState.fightView(content: Content): FightView? {
    val spoils = spoils.takeIf { counts }
    delve?.let { run ->
        val fight = run.state.fight ?: return null
        val t = run.table
        return FightView(
            fight = fight, results = run.rounds, mySeat = run.seat, names = t?.members?.associate { it.seat to it.name } ?: mapOf(0 to "You"),
            idle = t?.members?.associate { it.seat to it.idleSeconds }.orEmpty(), myChoice = run.moved?.let(Choice::of), waitingFor = t?.waitingFor.orEmpty(), autoGuardIn = t?.autoGuardIn,
            trouble = t?.trouble ?: Trouble.NONE, shared = t != null, help = help, looks = run.looks(hero), foe = content.enemies.getValue(fight.breed.id),
            place = content.cave(run.id).let { d -> content.place(d.place).copy(name = d.name, scene = if (run.state.here?.chamber == Chamber.BOSS) d.hall else d.scene) },
            asking = asking, told = told,
        )
    }
    val (place, foe) = content.foes[foe] ?: content.foes.getValue("boar")
    practice?.let {
        return FightView(
            it.state, it.results, 0, mapOf(0 to "You"), emptyMap(), null, emptyList(), null, Trouble.NONE, shared = false, help = help,
            looks = listOfNotNull(hero?.let { h -> 0 to h.appearance }).toMap(), spoils = spoils, foe = foe, place = place, asking = asking, told = told,
        )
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
        help = help,
        looks = c.members.mapNotNull { m -> m.fighter?.let { m.seat to it.appearance } }.toMap(),
        spoils = spoils, foe = foe, place = place, asking = asking, told = told,
    )
}

/** How everyone on the way through the mine looks, by seat. */
fun DelveRun.looks(hero: Hero?): Map<Int, Appearance> =
    table?.members?.mapNotNull { m -> m.fighter?.let { m.seat to it.appearance } }?.toMap() ?: listOfNotNull(hero?.let { 0 to it.appearance }).toMap()

private const val IDLE_AFTER = 8

class FightActions(val showKeys: Boolean, val choose: (Choice) -> Unit, val leave: () -> Unit, val again: () -> Unit, val help: () -> Unit, /** The answer to a skill, or null to let it be. */ val answer: (String?) -> Unit)

@Composable
fun FightScreen(view: FightView, actions: FightActions) {
    val teller = Teller(view.mySeat, view.names, view.foe)
    var open by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale
        when {
            // A question needs more height than a low window has below the place.
            maxWidth >= 760.dp && maxHeight >= (if (view.asking != null) 700.dp else 520.dp) -> Wide(view, teller, actions)
            maxWidth >= 600.dp && (maxHeight < 520.dp || view.asking != null) -> Lying(view, teller, actions, maxWidth / 2 / scale)
            view.asking != null -> Questioned(view, teller, actions, maxWidth / scale, minOf(maxHeight - 590.dp * scale, maxWidth / 1.9f))
            maxHeight / scale < 400.dp -> Scrolled(view, teller, actions, maxWidth / scale)
            else -> Tall(view, teller, actions, open, { open = !open }, maxWidth, maxWidth / scale)
        }
    }
}

/** A phone. What is left between the fixed parts goes to the place first and then to the history. */
@Composable
private fun Tall(view: FightView, teller: Teller, actions: FightActions, open: Boolean, toggle: () -> Unit, width: Dp, room: Dp) {
    val least = with(LocalDensity.current) { (if (open) 160.dp else 70.sp()).roundToPx() }
    val most = with(LocalDensity.current) { (width / if (view.results.isEmpty()) 1.35f else 1.6f).roundToPx() }
    val small = with(LocalDensity.current) { 96.dp.roundToPx() }
    val gap = with(LocalDensity.current) { Space.normal.roundToPx() }
    Layout(
        content = {
            Header(view, actions, room)
            if (!open) Scene(view, Modifier.layoutId("scene"))
            Moment(view, teller, Modifier.padding(horizontal = Space.wide), room)
            Party(view, Modifier.padding(horizontal = Space.wide))
            History(view, teller, open, toggle, Modifier.layoutId("history").padding(horizontal = Space.wide))
            Bottom(view, actions, room, Modifier.padding(horizontal = Space.wide).padding(bottom = Space.normal))
        },
        modifier = Modifier.fillMaxSize(),
    ) { parts, limits ->
        val loose = Constraints(maxWidth = limits.maxWidth, minWidth = limits.maxWidth)
        val fixed = parts.filter { it.layoutId == null }.associateWith { it.measure(loose) }
        val rest = (limits.maxHeight - fixed.values.sumOf { it.height } - gap * (parts.size - 1)).coerceAtLeast(0)
        val place = if (parts.any { it.layoutId == "scene" }) min(most, rest - least).let { if (it < small) 0 else it } else 0
        val all = parts.map {
            when (it.layoutId) {
                "scene" -> it.measure(Constraints.fixed(limits.maxWidth, place))
                "history" -> it.measure(Constraints.fixed(limits.maxWidth, rest - place))
                else -> fixed.getValue(it)
            }
        }
        layout(limits.maxWidth, limits.maxHeight) {
            var y = 0
            all.forEach { it.place(0, y); y += it.height + if (it.height > 0) gap else 0 }
        }
    }
}

private fun Int.sp(): Dp = Dp(toFloat())

/** A phone while a question waits: the place gets only what the question leaves over. */
@Composable
private fun Questioned(view: FightView, teller: Teller, actions: FightActions, room: Dp, picture: Dp) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.normal)) {
    Header(view, actions, room)
    if (picture >= 96.dp) Scene(view, Modifier.fillMaxWidth().height(picture))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.wide), Arrangement.spacedBy(Space.normal)) {
        Moment(view, teller, room = room)
        Bottom(view, actions, room)
    }
}

/** Very little height, or very large text: nothing is hidden, the screen scrolls. */
@Composable
private fun Scrolled(view: FightView, teller: Teller, actions: FightActions, room: Dp) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(Space.normal)) {
        val side = Modifier.padding(horizontal = Space.wide)
        Header(view, actions, room)
        Moment(view, teller, side, room)
        Bottom(view, actions, room, side)
        Party(view, side)
        LogLines(view, teller, side.padding(bottom = Space.wide), all = true)
    }

/** A phone on its side: the place on the left, everything to read and press on the right. */
@Composable
private fun Lying(view: FightView, teller: Teller, actions: FightActions, room: Dp) = Row(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f)) {
        Header(view, actions, room)
        Scene(view, Modifier.padding(top = Space.normal).fillMaxWidth().weight(1f))
    }
    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(Space.wide), Arrangement.spacedBy(Space.normal)) {
        Moment(view, teller, room = room)
        Bottom(view, actions, room)
        Party(view)
        LogLines(view, teller, all = true)
    }
}

/** A computer: the place across the window, below it who, what and what happened. */
@Composable
private fun Wide(view: FightView, teller: Teller, actions: FightActions) = Column(Modifier.fillMaxSize()) {
    Header(view, actions, 600.dp, Modifier.widthIn(max = 720.dp).align(Alignment.CenterHorizontally).padding(bottom = Space.normal))
    Scene(view, Modifier.fillMaxWidth().weight(1f))
    Row(Modifier.widthIn(max = 1280.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(Space.section), Arrangement.spacedBy(32.dp)) {
        Party(view, Modifier.weight(0.8f), stacked = true)
        // A question may need more room than the window has, but the place never disappears for it.
        Column(Modifier.weight(1.5f).then(if (view.asking != null) Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()) else Modifier), Arrangement.spacedBy(Space.normal)) {
            Moment(view, teller)
            Bottom(view, actions, 600.dp, pairs = true)
        }
        Column(Modifier.weight(1f).heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
            if (view.results.isEmpty()) Label(view.foe.story, colour = LocalColours.current.quiet) else LogLines(view, teller, Modifier, all = true)
        }
    }
}

@Composable
private fun Header(view: FightView, actions: FightActions, room: Dp, modifier: Modifier = Modifier) = Column(modifier) {
    val c = LocalColours.current
    val enemy = view.fight.enemy
    val round = "Round ${view.fight.round} of ${view.fight.breed.rounds}"
    TopLine(view.foe.name, actions.leave) {
        if (room >= 330.dp) Label(round, style = Type.small, colour = c.quiet)
        IconAction(Icon.HELP, if (view.help) "Hide the explanations" else "Explain this screen", actions.help, Modifier.padding(start = Space.tiny).offset(x = 12.dp), on = view.help)
    }
    Column(Modifier.padding(horizontal = Space.wide), Arrangement.spacedBy(Space.tiny)) {
        if (room < 330.dp) Label(round, style = Type.small, colour = c.quiet)
        Meter("Health", enemy.hp, enemy.maxHp, c.enemy)
        Meter("Stance", enemy.stance, enemy.maxStance, c.stance)
        if (view.help) Label(STANCE_HELP, style = Type.small, colour = c.quiet)
    }
}

// ---- The place and everyone in it

private const val PEOPLE = 1.42f
private const val BEAST = 1.62f

/** Everyone keeps the same distance to the middle, and moves closer only when the screen is narrow. */
private class Stand(view: PlaceView, people: Int) {
    private val reach = min(view.visible / 2, 400f)
    val seats = when (people) { 3 -> listOf(0.24f, 0.49f, 0.74f); 4 -> listOf(0.17f, 0.37f, 0.57f, 0.77f); else -> listOf(0.42f, 0.76f) }.map { view.centre - reach * it }
    val enemy = view.centre + reach * if (people > 2) 0.58f else 0.52f

    /** A crowd moves together and becomes a little smaller. */
    val size = if (people > 2) 0.88f else 1f
}

@Composable
private fun Scene(view: FightView, modifier: Modifier) {
    val fight = view.fight
    val here = fight.outcome == Outcome.ONGOING || fight.outcome == Outcome.LOST
    val figures = figures(view)
    PlacePicture(
        view.place.scene,
        "${view.place.name}. ${view.foe.name} " + if (here) "stands opposite you." else "is gone.",
        modifier,
        top = 60f,
        dim = LocalColours.current.dark,
        actors = { v ->
            val stand = Stand(v, fight.fighters.size)
            fight.fighters.sortedByDescending { it.seat }.map { f ->
                Actor(stranger(f.seat), stand.seats[f.seat], if (f.seat % 2 == 0) 410f else 378f, PEOPLE * stand.size, lean = -16f, fog = if (f.standing) 0f else 0.65f, figure = figures[f.seat])
            } + if (here) listOf(Actor(view.foe.art, stand.enemy, 408f, BEAST, contact = 0.86f, variant = view.foe.variant)) else emptyList()
        },
    ) { v -> Numbers(view, v) }
}

private fun stranger(seat: Int) = if (seat % 2 == 0) "hero.swordbearer" else "hero.ranger"

@Composable
private fun figures(view: FightView): Map<Int, Figure> {
    val art = LocalArt.current
    val content = LocalContent.current
    return remember(art, content, view.looks) { view.looks.mapValues { art.figure(it.value, content) } }
}

/** What the last round cost everyone, above their heads. */
@Composable
private fun BoxScope.Numbers(view: FightView, place: PlaceView) {
    val last = view.results.lastOrNull() ?: return
    if (view.myChoice != null) return
    val stand = Stand(place, view.fight.fighters.size)
    val c = LocalColours.current
    val critical = Color(0xFFF2C14E)
    val hits = last.events.filterIsInstance<FightEvent.Hit>()
    if (hits.isNotEmpty() && !view.fight.over) {
        Row(Modifier.offset(place.x(stand.enemy) - 60.dp, (place.y(150f) - 14.dp).coerceAtLeast(2.dp)).width(120.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            // Four numbers in a row say less than their sum.
            if (hits.size > 2) Number("${hits.sumOf { it.damage }}", if (hits.any { it.critical }) critical else Color.White, place)
            else hits.forEach { Number("${it.damage}", if (it.critical) critical else Color.White, place) }
        }
    }
    view.fight.fighters.forEach { f ->
        val lost = last.events.sumOf {
            when {
                it is FightEvent.Struck && it.seat == f.seat -> it.damage
                it is FightEvent.BracedRight && it.seat == f.seat -> it.damage
                it is FightEvent.BracedWrong && it.seat == f.seat -> it.damage
                it is FightEvent.Read && it.seat == f.seat -> it.damage
                else -> 0
            }
        }
        if (lost > 0 && !view.fight.over) {
            Box(Modifier.offset(place.x(stand.seats[f.seat]) - 48.dp, (place.y(if (f.seat % 2 == 0) 214f else 182f) - 20.dp).coerceAtLeast(2.dp)).width(80.dp), Alignment.Center) {
                Number("\u2212$lost", if (c.dark) Color(0xFFFFB3AB) else Color(0xFFFFC2BA), place)
            }
        }
    }
}

/** A number on the picture, with the same ink line as the drawings. The history says the same in words. */
@Composable
private fun Number(text: String, colour: Color, place: PlaceView) = Box(Modifier.clearAndSetSemantics { }) {
    // As large as the people under it allow.
    val style = Type.damage.let { it.copy(fontSize = it.fontSize * (place.scale / 0.58f).coerceIn(0.6f, 1.25f)) }
    val ink = with(LocalDensity.current) { 5.dp.toPx() }
    BasicText(text, style = style.copy(color = Color(0xFF2B2E3B), drawStyle = Stroke(ink, join = StrokeJoin.Round)))
    BasicText(text, style = style.copy(color = colour))
}

// ---- What happens now

@Composable
private fun Moment(view: FightView, teller: Teller, modifier: Modifier = Modifier, room: Dp = 600.dp) {
    val c = LocalColours.current
    if (view.fight.over) return Ending(view, teller, modifier)
    val text = teller.intent(view.fight.intent, view.fight.breed)
    Column(modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            IconMark(text.icon, c.enemy)
            Column {
                Label(text.text, style = Type.strong)
                (text.note ?: teller.body(view.fight))?.let { Label(it, style = Type.small, colour = c.quiet) }
            }
        }
        view.told?.takeIf { view.asking == null && view.myChoice == null }?.let { v ->
            if (v.good) Mark(Icon.CHECK, "Right.", colour = c.party, style = Type.smallStrong)
            else Mark(Icon.AGAIN, "Not quite. " + (v.tell ?: "It was ${v.right}."), colour = c.text)
        }
        if (view.fight.fighters[view.mySeat].tied) Mark(Icon.LOCK, "Your arms are tied. Break or guard to tear free, breaking counts double.", colour = c.warning)
        view.word?.let { word ->
            val box = Modifier.fillMaxWidth().clip(Shapes.button).background(c.surface).border(1.5.dp, c.line, Shapes.button).padding(horizontal = Space.wide, vertical = Space.small)
            if (room >= 330.dp) Row(box, Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
                // One word stands large, a whole sentence needs the room for its end.
                if (word.not == null) Row(Modifier.weight(1f), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
                    Label(word.call, style = Type.bigWord, colour = c.special, maxLines = 1)
                    Sound(word.call)
                } else Column(Modifier.weight(1f)) { Sentences(word.call) }
                if (!view.alone) WhoSees(view, Alignment.End)
            } else Column(box) {
                if (word.not != null) Sentences(word.call) else {
                    Label(word.call, style = Type.bigWord, colour = c.special, maxLines = 1)
                    Sound(word.call)
                }
                if (!view.alone) WhoSees(view, Alignment.Start)
            }
        }
        if (view.meanings && !view.alone) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            IconMark(Icon.TALK, c.special)
            Label("Ask ${view.reader} for the word", colour = c.special, style = Type.strong)
        }
    }
}

/** A longer call. A line never ends in the middle of a sentence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sentences(call: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.tiny)) { call.split("。").filter { it.isNotEmpty() }.forEach { Label("$it。", style = Type.board, colour = LocalColours.current.special, maxLines = 1) } }
    Sound(call)
}

/** For everyone who has not learned these signs yet. It says how the word sounds, not what it means. */
@Composable
private fun Sound(word: String) {
    if (LocalSounds.current(word)) Label(Kana.romaji(word), colour = LocalColours.current.quiet)
}

@Composable
private fun WhoSees(view: FightView, side: Alignment.Horizontal) = Column(horizontalAlignment = side) {
    val c = LocalColours.current
    Label("Tell ${view.others}", style = Type.strong, maxLines = 2)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.tiny)) {
        IconMark(Icon.EYE, c.quiet, size = Sizes.smallIcon)
        Label("Only you see it", style = Type.small, colour = c.quiet)
    }
}

@Composable
private fun Ending(view: FightView, teller: Teller, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(Space.tiny)) {
    val c = LocalColours.current
    val outcome = view.fight.outcome
    Label(
        when (outcome) {
            Outcome.WON -> "Victory"
            Outcome.LOST -> "Defeat"
            else -> "No winner"
        },
        style = Type.title,
        colour = when (outcome) {
            Outcome.WON -> c.party
            Outcome.LOST -> c.enemy
            else -> c.text
        },
    )
    Label(teller.outcome(outcome))
    val content = LocalContent.current
    view.spoils?.forEach { Happened(it.line(content)) }
    if (view.shared) Label("Result ${view.fight.checksum().take(4).uppercase()}, the same for ${if (view.names.size > 2) "all" else "both"} of you.", style = Type.small, colour = c.quiet)
}

// ---- Who is here

@Composable
private fun Party(view: FightView, modifier: Modifier = Modifier, stacked: Boolean = false) {
    val people = view.fight.fighters.sortedByDescending { it.seat == view.mySeat }
    if (stacked) Column(modifier, Arrangement.spacedBy(Space.wide)) { people.forEach { Member(view, it.seat, Modifier.fillMaxWidth()) } }
    else Column(modifier, Arrangement.spacedBy(Space.small)) {
        people.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.wide)) {
                row.forEach { Member(view, it.seat, Modifier.weight(1f)) }
                if (row.size == 1 && people.size > 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private enum class Status(val icon: Icon, val say: String) { CHOOSING(Icon.CHOOSING, "Choosing"), READY(Icon.CHECK, "Ready"), AWAY(Icon.AWAY, "Away"), FALLEN(Icon.FALLEN, "Fallen") }

private fun status(view: FightView, seat: Int): Status = when {
    !view.fight.fighters[seat].standing -> Status.FALLEN
    seat == view.mySeat && view.myChoice != null -> Status.READY
    seat != view.mySeat && (view.idle[seat] ?: 0) >= IDLE_AFTER -> Status.AWAY
    seat in view.waitingFor -> Status.CHOOSING
    else -> Status.READY
}

/** You are the one with the coloured ring. */
@Composable
private fun Member(view: FightView, seat: Int, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
    val c = LocalColours.current
    val me = seat == view.mySeat
    val f = view.fight.fighters[seat]
    val frame = Modifier.size(44.dp).clip(CircleShape).background(c.field).border(if (me) 2.5.dp else 1.5.dp, if (me) c.primary else c.line, CircleShape)
    val figure = figures(view)[seat]
    if (figure != null) FigurePicture(figure, null, frame, head = true) else Picture(stranger(seat), null, frame, head = true)
    Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(if (me) "You" else view.names[seat] ?: "Friend", Modifier.weight(1f), Type.smallStrong, maxLines = 1)
            if (view.shared && !view.fight.over) status(view, seat).let {
                IconMark(it.icon, if (it == Status.READY) c.party else c.quiet, size = Sizes.smallIcon, description = it.say)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Bar(f.hp, f.maxHp, c.party, Modifier.weight(1f))
            Label("${f.hp}/${f.maxHp}", style = Type.small, maxLines = 1)
        }
    }
}

// ---- What happened

@Composable
private fun History(view: FightView, teller: Teller, open: Boolean, toggle: () -> Unit, modifier: Modifier) {
    if (view.results.isEmpty()) return Label(view.foe.story, modifier, colour = LocalColours.current.quiet)
    val say = if (open) "Show the place again" else "Show the whole fight"
    Row(modifier.clipToBounds().clickable(onClickLabel = say, onClick = toggle)) {
        if (open) LogLines(view, teller, Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), all = true)
        else Whole(Modifier.weight(1f).fillMaxHeight()) { LogLines(view, teller, all = false) }
        IconMark(if (open) Icon.OPEN else Icon.CLOSE, LocalColours.current.quiet, Modifier.padding(start = Space.small), size = 20.dp, description = say)
    }
}


/** Shows as many lines as fit and never half of one. */
@Composable
private fun Whole(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { parts, limits ->
    val gap = 2.dp.roundToPx()
    var y = 0
    val shown = buildList {
        for (part in parts) {
            val line = part.measure(Constraints(maxWidth = limits.maxWidth, minWidth = limits.maxWidth))
            if (y + line.height > limits.maxHeight) break
            add(y to line)
            y += line.height + gap
        }
    }
    layout(limits.maxWidth, limits.maxHeight) { shown.forEach { (at, line) -> line.place(0, at) } }
}

/** Newest first. The short version keeps the events of the last round that matter most. */
@Composable
private fun LogLines(view: FightView, teller: Teller, modifier: Modifier, all: Boolean) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) { LogLines(view, teller, all) }

@Composable
private fun LogLines(view: FightView, teller: Teller, all: Boolean) {
    val c = LocalColours.current
    view.results.reversed().take(if (all) Int.MAX_VALUE else 3).forEachIndexed { i, round ->
        Label("Round ${round.round}", Modifier.padding(top = if (i == 0) 0.dp else Space.small), Type.small, c.quiet)
        val lines = round.events.map(teller::line).filter { it.weight > 0 }
        val kept = if (all || i > 0) lines else lines.sortedByDescending { it.weight }.take(4).toSet().let { best -> lines.filter { it in best } }
        kept.forEach { Happened(it) }
    }
}

/** An icon, a few words and an amount. The fight and the news use the same line. */
@Composable
fun Happened(line: LogLine, modifier: Modifier = Modifier) {
    val c = LocalColours.current
    val colour = when (line.tone) {
        Tone.PLAIN -> c.text
        Tone.SPECIAL -> c.special
        Tone.HURT -> c.enemy
        Tone.GOOD -> c.party
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        IconMark(line.icon, if (line.tone == Tone.PLAIN) c.quiet else colour, size = Sizes.smallIcon)
        Label(line.text, Modifier.weight(1f), if (line.weight > 2) Type.smallStrong else Type.small, if (line.weight > 2) colour else c.text)
        if (line.value != null) Label(line.value, style = Type.smallStrong, colour = colour)
    }
}

// ---- What you can do

@Composable
private fun Bottom(view: FightView, actions: FightActions, room: Dp, modifier: Modifier = Modifier, pairs: Boolean = false) =
    Column(modifier, Arrangement.spacedBy(Space.small)) {
        TroubleLine(view)
        when {
            view.fight.over -> Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action("Back", actions.leave, Modifier.weight(1f), if (view.shared) Emphasis.MAIN else Emphasis.NORMAL)
                if (!view.shared) Action("Fight again", actions.again, Modifier.weight(1f), Emphasis.MAIN)
            }
            view.trouble == Trouble.GONE -> Action("Back", actions.leave, Modifier.fillMaxWidth(), Emphasis.MAIN)
            view.asking != null -> AskedFor(view, view.asking, actions, pairs)
            else -> Choices(view, actions, room)
        }
    }

@Composable
private fun TroubleLine(view: FightView) {
    val c = LocalColours.current
    val mine = view.mySeat in view.waitingFor && view.myChoice == null
    val (text, colour) = when {
        view.trouble == Trouble.GONE -> "This fight no longer exists on the server." to c.error
        view.trouble == Trouble.DISAGREEMENT -> "The two devices disagree. Please report it." to c.error
        view.trouble == Trouble.RECONNECTING -> "No connection. Your choice is saved." to c.warning
        view.fight.over || !view.shared || view.autoGuardIn == null -> return
        mine -> "You guard by yourself in ${view.autoGuardIn} s" to c.warning
        view.waitingFor.isNotEmpty() -> view.waitingFor.filter { it != view.mySeat }.mapNotNull { view.names[it] }.let { "${it.joinToString(" and ").ifEmpty { view.friend }} ${if (it.size > 1) "guard" else "guards"} in ${view.autoGuardIn} s" } to c.quiet
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.tiny)) {
        IconMark(Icon.AWAY, colour, size = Sizes.smallIcon)
        Label(text, style = Type.small, colour = colour)
    }
}

/** The question behind a Japanese skill. Nothing runs out while one thinks, only a friend may wait. */
@Composable
private fun ColumnScope.AskedFor(view: FightView, asking: Asking, actions: FightActions, pairs: Boolean) {
    val c = LocalColours.current
    val seal = view.fight.intent == Intent.Seal && asking.choice == Choice.SHIELD
    val plain = if (asking.choice.plain == Choice.ATTACK) "a plain attack" else "a plain guard"
    Mark(asking.choice.text(0).icon, if (seal) "What does the sign say?" else asking.choice.title, colour = c.special, style = Type.strong)
    Prompt(asking.question)
    if (asking.question.ask == Ask.BUILD) Built(asking.question, asking.round, false, asking.tiles, actions.answer)
    else Options(asking.question, false, actions.showKeys, pairs, actions.answer)
    Action("Let it be", { actions.answer(null) }, Modifier.fillMaxWidth())
    Label("If you are wrong, or let it be, it becomes $plain.", style = Type.small, colour = c.quiet)
}

/** Focus grows by one each round, and the Japanese skills use it up. */
@Composable
private fun Focus(view: FightView) {
    val c = LocalColours.current
    val me = view.fight.fighters[view.mySeat]
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Focus ${me.focus} of ${Fight.FOCUS}" }, Arrangement.spacedBy(Space.tiny), Alignment.CenterVertically) {
        Label("Focus", Modifier.padding(end = Space.tiny), Type.small, c.quiet)
        repeat(Fight.FOCUS) { i -> Box(Modifier.size(12.dp).clip(CircleShape).background(if (i < me.focus) c.special else c.background).border(1.5.dp, if (i < me.focus) c.special else c.line, CircleShape)) }
    }
}

/** The Japanese skills that can be used in this round. */
@Composable
private fun Spoken(view: FightView, options: List<Choice>, actions: FightActions, room: Dp) {
    val c = LocalColours.current
    val me = view.fight.fighters[view.mySeat]
    val seal = view.fight.intent == Intent.Seal
    if (me.loadout.skills.isEmpty() && !seal) return
    val shown = options.filter { it in Choice.JAPANESE }
    @Composable fun one(choice: Choice, modifier: Modifier) {
        val free = seal && choice == Choice.SHIELD
        val picked = view.myChoice == choice
        Action(
            if (free) "Read the sign" else choice.text(0).label, { actions.choose(choice) }, modifier, if (free) Emphasis.MAIN else Emphasis.NORMAL,
            enabled = view.myChoice == null || picked, chosen = picked, icon = if (free) Icon.EYE else null, note = if (free) null else "${me.loadout.cost(choice)} focus",
            key = if (actions.showKeys) "${options.indexOf(choice) + 1}" else null, dense = !free && shown.size > 3 && room < 400.dp,
        )
    }
    if (seal && Choice.SHIELD in shown) one(Choice.SHIELD, Modifier.fillMaxWidth())
    if (me.loadout.skills.isEmpty()) return
    val rest = if (seal) shown - Choice.SHIELD else shown
    if (rest.isNotEmpty()) (if (room < 330.dp) rest.chunked(2) else listOf(rest)).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) { row.forEach { one(it, Modifier.weight(1f).fillMaxHeight()) } }
    }
    if (view.help) rest.forEach { Label("${it.title}: ${it.text(0).help?.replaceFirstChar { l -> l.lowercase() }}.", style = Type.small, colour = c.quiet) }
    Focus(view)
}

@Composable
private fun Choices(view: FightView, actions: FightActions, room: Dp) {
    val options = Fight.choicesFor(view.fight, view.mySeat)
    if (options.isEmpty()) {
        Label("You fell. ${view.friend} ${if (view.names.size > 2) "fight" else "fights"} on.", Modifier.fillMaxWidth().padding(vertical = Space.wide), colour = LocalColours.current.quiet, align = TextAlign.Center)
        return
    }
    // A different order each time, so the word has to be read.
    val turn = ((view.fight.randomState ushr 4) % 3).toInt()
    val braces = options.filter { it.braces != null }.let { if (view.meanings) it.drop(turn) + it.take(turn) else it }
    val rest = options - braces.toSet() - Choice.JAPANESE.toSet()
    val many = braces.isEmpty() && rest.size > 2
    val rows = if (many && (room < 330.dp || (view.help && rest.size > 3 && room < 480.dp))) rest.chunked(2) else listOf(rest)
    (listOf(braces) + rows).filter { it.isNotEmpty() }.forEach { row ->
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
            row.forEach { choice ->
                val text = choice.text(view.fight.fighters[view.mySeat].potions)
                val picked = view.myChoice == choice
                Action(
                    text = text.label,
                    onClick = { actions.choose(choice) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    emphasis = if (choice == Choice.ATTACK || choice.braces != null) Emphasis.MAIN else Emphasis.NORMAL,
                    enabled = view.myChoice == null || picked,
                    chosen = picked,
                    icon = text.icon,
                    tall = many || choice.braces != null,
                    word = choice.braces?.japanese?.takeIf { view.spelled },
                    note = text.help?.takeIf { view.help && many },
                    key = if (actions.showKeys) "${options.indexOf(choice) + 1}" else null, dense = row.size > 3 && room < 400.dp,
                )
            }
            if (row.size == 1 && rows.size > 1) Spacer(Modifier.weight(1f))
        }
    }
    Spoken(view, options, actions, room)
}
