package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DelveRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Told
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Teach
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.FightEvent
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.session.fight
import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Foe
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Place
import io.github.abecedapo.tabiji.world.appearance
import kotlinx.coroutines.delay
import kotlin.math.min

/** The same screen shows a practice fight and a shared one. */
data class FightView(
    val fight: FightState,
    val results: List<RoundResult>,
    val mySeat: Int,
    val names: Map<Int, String>,
    val idle: Map<Int, Int>,
    /** This player has answered, and somebody else has not. */
    val answered: Boolean,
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
    val asking: Asking? = null,
    /** How the last answer was. */
    val told: Told? = null,
    /** What this fight has taught, and what became of it. */
    val taught: List<Teach> = emptyList(),
    val gained: List<News> = emptyList(),
    /** A final exam has only its own questions. */
    val exam: Boolean = false,
) {
    /** Everybody else, in the middle and at the beginning of a sentence. */
    val others: String get() = if (names.size > 2) "the others" else names.entries.firstOrNull { it.key != mySeat }?.value ?: "your friend"
    val friend: String get() = others.replaceFirstChar { it.uppercase() }

    /** Whoever sees the word of this round. */
    val reader: String get() = names[(fight.intent as? Intent.Heavy)?.wordSeat] ?: others

    /** Only this player sees the word that everybody needs. */
    val calls: Boolean get() = fight.activeSeats.size > 1 && (fight.intent as? Intent.Heavy)?.wordSeat == mySeat
}

fun GameState.fightView(content: Content): FightView? {
    val spoils = spoils.takeIf { counts }
    delve?.let { run ->
        val fight = run.state.fight ?: return null
        val t = run.table
        return FightView(
            fight = fight, results = run.rounds, mySeat = run.seat, names = t?.members?.associate { it.seat to it.name } ?: mapOf(0 to "You"),
            idle = t?.members?.associate { it.seat to it.idleSeconds }.orEmpty(), answered = answered, waitingFor = t?.waitingFor.orEmpty(), autoGuardIn = t?.autoGuardIn,
            trouble = t?.trouble ?: Trouble.NONE, shared = t != null, help = help, looks = run.looks(hero), foe = content.enemies.getValue(fight.breed.id),
            place = content.cave(run.id).let { d -> content.place(d.place).copy(name = d.name, scene = if (run.state.here?.chamber == Chamber.BOSS) d.hall else d.scene) },
            asking = asking, told = told, taught = taught, gained = gained, exam = exam != null,
        )
    }
    val (place, foe) = content.foes[foe] ?: ((hero?.let { content.place(it.place) } ?: content.foes.getValue("boar").first) to if (exam != null) content.examiner else content.straw)
    practice?.let {
        return FightView(
            it.state, it.results, 0, mapOf(0 to "You"), emptyMap(), false, emptyList(), null, Trouble.NONE, shared = false, help = help,
            looks = listOfNotNull(hero?.let { h -> 0 to h.appearance }).toMap(), spoils = spoils, foe = foe, place = place, asking = asking, told = told, taught = taught, gained = gained, exam = exam != null,
        )
    }
    val c = coop ?: return null
    return FightView(
        fight = c.fight,
        results = c.results,
        mySeat = c.info.seat,
        names = c.members.associate { it.seat to it.name },
        idle = c.members.associate { it.seat to it.idleSeconds },
        answered = answered,
        waitingFor = c.waitingFor,
        autoGuardIn = c.autoGuardIn,
        trouble = c.trouble,
        shared = true,
        help = help,
        looks = c.members.mapNotNull { m -> m.fighter?.let { m.seat to it.appearance } }.toMap(),
        spoils = spoils, foe = foe, place = place, asking = asking, told = told, taught = taught, gained = gained, exam = exam != null,
    )
}

/** How everyone on the way through the mine looks, by seat. */
fun DelveRun.looks(hero: Hero?): Map<Int, Appearance> =
    table?.members?.mapNotNull { m -> m.fighter?.let { m.seat to it.appearance } }?.toMap() ?: listOfNotNull(hero?.let { 0 to it.appearance }).toMap()

private const val IDLE_AFTER = 8

/** What a player can do in a fight. */
class FightActions(val showKeys: Boolean, private val controller: Controller) {
    fun answer(given: String?) = controller.answer(given)
    fun late() = controller.late()
    fun drink() = controller.drink()
    fun goOn() = controller.goOn()
    fun understood() = controller.understood()
    fun leave() = controller.back()
    fun again() = controller.again()
    fun help() = controller.toggleHelp()
}

/** Above who is here, in the middle the place, below it one question. Everything else is behind the question mark. */
@Composable
fun FightScreen(view: FightView, actions: FightActions) {
    val teller = Teller(view.mySeat, view.names, view.foe)
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val height = maxHeight
        if (maxWidth >= 600.dp && maxHeight < 520.dp) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                Top(view, actions, wide = false)
                Stage(view, teller, Modifier.fillMaxWidth().weight(1f))
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(Space.wide), Arrangement.spacedBy(Space.normal)) { Below(view, teller, actions, pairs = true) }
        } else {
            val wide = maxWidth >= WideFrom
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Top(view, actions, wide)
                Stage(view, teller, Modifier.fillMaxWidth().weight(1f))
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().heightIn(max = height * (if (wide) 0.62f else 0.7f)).verticalScroll(rememberScrollState()).padding(horizontal = Space.page, vertical = if (wide) Space.page else Space.wide),
                    Arrangement.spacedBy(Space.normal),
                ) { Below(view, teller, actions, pairs = wide) }
            }
        }
        if (view.help) SheetPage("How a fight works", actions::help) { Explained(view, teller) }
    }
}

// ---- Who is here

@Composable
private fun Top(view: FightView, actions: FightActions, wide: Boolean) = Column(Modifier.fillMaxWidth().padding(bottom = Space.small), Arrangement.spacedBy(Space.small)) {
    val people = view.fight.fighters.sortedByDescending { it.seat == view.mySeat }
    Row(Modifier.fillMaxWidth().padding(end = Space.small), Arrangement.spacedBy(Space.wide), Alignment.CenterVertically) {
        IconAction(Icon.BACK, "Leave the fight", actions::leave)
        if (wide) {
            Row(Modifier.weight(if (people.size > 1) 1.6f else 1f), Arrangement.spacedBy(Space.wide)) { people.forEach { Member(view, it.seat, Modifier.weight(1f), small = people.size > 2) } }
            Spacer(Modifier.weight(0.3f))
        }
        Enemy(view, Modifier.weight(1f))
        IconAction(Icon.HELP, "How a fight works", actions::help, on = view.help)
    }
    if (!wide) people.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.page), Arrangement.spacedBy(Space.wide)) { row.forEach { Member(view, it.seat, Modifier.weight(1f), small = people.size > 1) } }
    }
}

/** Its health, and below that its balance as a thin line. */
@Composable
private fun Enemy(view: FightView, modifier: Modifier) {
    val c = LocalColours.current
    val e = view.fight.enemy
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "${view.foe.name}, health ${e.hp} of ${e.maxHp}, balance ${e.stance} of ${e.maxStance}" }, Arrangement.spacedBy(3.dp)) {
        Row(Modifier.clearAndSetSemantics { }) {
            Label(view.foe.name, Modifier.weight(1f), Type.smallStrong, maxLines = 1)
            Label("${e.hp}", style = Type.small, colour = c.quiet)
        }
        Bar(e.hp, e.maxHp, c.enemy, Modifier.fillMaxWidth())
        Bar(e.stance, e.maxStance, c.stance, Modifier.fillMaxWidth(), height = 4.dp)
    }
}

private enum class Status(val icon: Icon, val say: String) { CHOOSING(Icon.CHOOSING, "Thinking"), READY(Icon.CHECK, "Ready"), AWAY(Icon.AWAY, "Away"), FALLEN(Icon.FALLEN, "Fallen") }

private fun status(view: FightView, seat: Int): Status = when {
    !view.fight.fighters[seat].standing -> Status.FALLEN
    seat == view.mySeat && view.answered -> Status.READY
    seat != view.mySeat && (view.idle[seat] ?: 0) >= IDLE_AFTER -> Status.AWAY
    seat in view.waitingFor -> Status.CHOOSING
    else -> Status.READY
}

/** The one with the coloured frame is you. */
@Composable
private fun Member(view: FightView, seat: Int, modifier: Modifier, small: Boolean) = Row(modifier, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
    val c = LocalColours.current
    val me = seat == view.mySeat
    val f = view.fight.fighters[seat]
    if (!small) {
        val frame = Modifier.size(40.dp).clip(Shapes.field).background(c.field).border(if (me) 2.dp else 1.5.dp, if (me) c.primary else c.line, Shapes.field)
        val figure = figures(view)[seat]
        if (figure != null) FigurePicture(figure, null, frame, head = true) else Picture(stranger(seat), null, frame, head = true)
    }
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.tiny)) {
            Label(if (me) "You" else view.names[seat] ?: "Friend", Modifier.weight(1f), Type.smallStrong, maxLines = 1)
            if (view.shared && !view.fight.over) status(view, seat).let { IconMark(it.icon, if (it == Status.READY) c.party else c.quiet, size = Sizes.smallIcon, description = it.say) }
            Label("${f.hp}", style = Type.small, colour = c.quiet, maxLines = 1)
        }
        Bar(f.hp, f.maxHp, c.party, Modifier.fillMaxWidth())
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
    if (view.answered) return
    val stand = Stand(place, view.fight.fighters.size)
    val c = LocalColours.current
    val critical = Color(0xFFF2C14E)
    val hits = last.events.filterIsInstance<FightEvent.Hit>()
    val back = last.events.filterIsInstance<FightEvent.Returned>().sumOf { it.damage }
    if (back > 0 && !view.fight.over) Box(Modifier.offset(place.x(stand.enemy) - 48.dp, (place.y(150f) - 14.dp).coerceAtLeast(2.dp)).width(96.dp), Alignment.Center) { Number("$back", Color.White, place) }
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
                it is FightEvent.Blocked && it.seat == f.seat -> it.damage
                it is FightEvent.Shocked && it.seat == f.seat -> it.damage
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

/** The place, and one line about the last thing that mattered. */
@Composable
private fun Stage(view: FightView, teller: Teller, modifier: Modifier) = Box(modifier) {
    val c = LocalColours.current
    Scene(view, Modifier.fillMaxSize())
    val last = view.results.lastOrNull()?.events?.map(teller::line)?.filter { it.weight > 2 }?.maxByOrNull { it.weight }
    if (last != null && !view.fight.over) Box(Modifier.align(Alignment.BottomCenter).padding(Space.small).widthIn(max = 520.dp).clip(Shapes.field).background(c.background).padding(horizontal = Space.normal, vertical = Space.tiny)) { Happened(last) }
}

// ---- One question at a time

@Composable
private fun ColumnScope.Below(view: FightView, teller: Teller, actions: FightActions, pairs: Boolean) {
    TroubleLine(view)
    val told = view.told
    val asking = view.asking
    when {
        view.fight.over -> {
            Ending(view, teller)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action("Back", actions::leave, Modifier.weight(1f), if (view.shared) Emphasis.MAIN else Emphasis.NORMAL)
                if (!view.shared) Action(if (view.exam) "Try again" else "Fight again", actions::again, Modifier.weight(1f), Emphasis.MAIN)
            }
        }
        view.trouble == Trouble.GONE -> Action("Back", actions::leave, Modifier.fillMaxWidth(), Emphasis.MAIN)
        told?.waits == true -> Mistake(told, actions)
        asking?.teaches == true -> New(asking.challenge.teach!!, actions)
        asking != null -> Question(view, teller, asking, actions, pairs)
        !view.fight.fighters[view.mySeat].standing -> Waiting("You fell. ${view.friend} ${if (view.names.size > 2) "fight" else "fights"} on.")
        view.answered -> Waiting("Waiting for ${view.waitingFor.mapNotNull { view.names[it] }.joinToString(" and ").ifEmpty { view.others }}")
        else -> Waiting("${teller.turn(view.fight)}.")
    }
}

@Composable
private fun Waiting(text: String) = Label(text, Modifier.fillMaxWidth().padding(vertical = Space.section), colour = LocalColours.current.quiet, align = TextAlign.Center)

@Composable
private fun ColumnScope.Question(view: FightView, teller: Teller, asking: Asking, actions: FightActions, pairs: Boolean) {
    val c = LocalColours.current
    val q = asking.question
    val me = view.fight.fighters[view.mySeat]
    Row(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
        IconMark(if (asking.strikes) Icon.ATTACK else Icon.GUARD, if (asking.strikes) c.primary else c.enemy)
        Column(Modifier.weight(1f)) {
            Label(teller.turn(view.fight), style = Type.strong)
            (teller.note(view.fight) ?: if (asking.strikes) if (view.exam) "The exam has a clock for this as well." else "Answer right to hit." else if (asking.challenge.seconds == null) "Answer right to block it." else "Answer in time to block it.").let { Label(it, style = Type.small, colour = c.quiet) }
        }
        if (asking.strikes && me.spellNext) Mark(Icon.STAR, "Spell next", colour = c.special, style = Type.smallStrong)
        else if (asking.strikes && me.streak > 1) Mark(Icon.STAR, "${me.streak} in a row", colour = c.special, style = Type.smallStrong)
        if (asking.strikes && me.canDrink) Action("${me.potions}", actions::drink, Modifier.semantics { contentDescription = "Drink a remedy, ${me.potions} left" }, icon = Icon.POTION)
    }
    asking.challenge.seconds?.let { Clock(asking, it, actions) }
    if (asking.blind) {
        Mark(Icon.TALK, "Only ${view.reader} sees the word. Ask what it is.", Modifier.align(Alignment.CenterHorizontally).padding(vertical = Space.small), c.special, Type.strong)
    } else {
        Prompt(q)
        if (view.calls) Mark(Icon.EYE, "Only you see it. Tell ${view.others}.", Modifier.align(Alignment.CenterHorizontally), c.special, Type.strong)
    }
    when (q.ask) {
        Ask.TYPE -> Typing(asking, actions)
        Ask.BUILD -> Built(q, asking.turn, false, asking.challenge.tiles, actions::answer)
        else -> Options(q, false, actions.showKeys, pairs, actions::answer)
    }
}

/** Something new, large and alone on the page. The fight waits for as long as it takes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.New(teach: Teach, actions: FightActions) {
    val c = LocalColours.current
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally) {
        Mark(Icon.LEARN, if (teach.lesson.isEmpty()) "A new word" else "New: ${teach.lesson}", colour = c.special, style = Type.smallStrong)
        if (' ' in teach.face) Phrase(teach.face, Type.board, c.special, Modifier.fillMaxWidth(), centred = true) else Label(teach.face, style = if (teach.face.length <= 2) Type.sign else Type.bigWord, colour = c.special, align = TextAlign.Center)
        teach.sound?.let { Label(it, style = Type.heading, align = TextAlign.Center) }
        teach.meaning?.let { Label(it, style = Type.heading, align = TextAlign.Center) }
        if (teach.samples.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.wide, Alignment.CenterHorizontally)) { teach.samples.forEach { Label("$it ${Kana.romaji(it)}", colour = c.quiet) } }
        Hear(teach.face)
        teach.text?.let { Speech(it, Modifier.widthIn(max = TextWidth)) }
    }
    Action("Got it", actions::understood, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (actions.showKeys) "Enter" else null)
}

/** A moment to look, then the time runs. In its last third only half of the blow can be blocked. */
@Composable
private fun Clock(asking: Asking, seconds: Int, actions: FightActions) {
    val c = LocalColours.current
    var left by remember(asking.turn) { mutableFloatStateOf(1f) }
    LaunchedEffect(asking.turn) {
        delay(LOOK)
        val steps = seconds * 1000 / TICK
        for (i in steps - 1 downTo 0) {
            delay(TICK.toLong())
            left = i / steps.toFloat()
            if (i == steps / 3) actions.late()
        }
        actions.answer(null)
    }
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { }, Arrangement.spacedBy(Space.tiny)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 12.dp).clip(Shapes.bar).background(c.line)) { Box(Modifier.fillMaxWidth(left).heightIn(min = 12.dp).background(if (asking.late) c.warning else c.party)) }
        if (asking.late) Label("Hurry. This blocks only half of it.", style = Type.small, colour = c.warning)
    }
}

private const val LOOK = 700L
private const val TICK = 50

/** The answer counts as soon as it is right, so nobody loses time with a button. */
@Composable
private fun Typing(asking: Asking, actions: FightActions) {
    var text by remember(asking.turn) { mutableStateOf("") }
    var wrong by remember(asking.turn) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(asking.turn) { runCatching { focus.requestFocus() } }
    val timed = asking.challenge.seconds != null
    Field(
        text, { text = it.take(24); wrong = false; if (asking.question.accepts(text)) actions.answer(text) }, if (wrong) "Not that. Try again." else "In Latin letters", Modifier.focusRequester(focus), Type.heading, TextAlign.Center,
        KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
    ) { if (text.isNotBlank()) { if (timed) { wrong = true; text = "" } else actions.answer(text) } }
    if (!timed) Action("Check", { actions.answer(text) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = text.isNotBlank())
}

/** What was wrong, for as long as one wants to read it. Nothing runs in the meantime. */
@Composable
private fun ColumnScope.Mistake(told: Told, actions: FightActions) {
    val c = LocalColours.current
    val q = told.question
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally) {
        Mark(Icon.AGAIN, if (told.verdict.given.isEmpty() && !told.deed.strikes) "Too late" else "Not quite", colour = c.warning, style = Type.strong)
        // The Japanese side stands large, whichever of the two was asked for.
        val (large, below) = if (q.ask == Ask.SIGN || q.ask == Ask.WORD || q.ask == Ask.BUILD) q.right to q.prompt else q.prompt to q.right
        if (large != below) Phrase(large, if (large.length > 12) Type.board else Type.bigWord, c.special, Modifier.fillMaxWidth(), centred = true)
        Label(below, style = Type.heading, align = TextAlign.Center)
        told.verdict.tell?.let { Label(it, colour = c.quiet, align = TextAlign.Center) }
    }
    Action("Go on", actions::goOn, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (actions.showKeys) "Enter" else null)
}

@Composable
private fun TroubleLine(view: FightView) {
    val c = LocalColours.current
    val (text, colour) = when {
        view.trouble == Trouble.GONE -> "This fight no longer exists on the server." to c.error
        view.trouble == Trouble.DISAGREEMENT -> "The two devices disagree. Please report it." to c.error
        view.trouble == Trouble.RECONNECTING -> "No connection. Your answer is saved." to c.warning
        view.fight.over || !view.shared || view.autoGuardIn == null -> return
        view.mySeat in view.waitingFor && !view.answered -> "The others are ready. ${view.autoGuardIn} s left" to c.warning
        else -> "${view.autoGuardIn} s left for ${view.waitingFor.filter { it != view.mySeat }.mapNotNull { view.names[it] }.joinToString(" and ").ifEmpty { view.others }}" to c.quiet
    }
    Mark(Icon.AWAY, text, colour = colour)
}

@Composable
private fun Ending(view: FightView, teller: Teller) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.tiny)) {
    val c = LocalColours.current
    val outcome = view.fight.outcome
    Label(
        if (view.exam) (if (outcome == Outcome.WON) "Exam passed" else "Not yet") else when (outcome) { Outcome.WON -> "Victory"; Outcome.LOST -> "Defeat"; else -> "No winner" }, style = Type.title,
        colour = when (outcome) { Outcome.WON -> c.party; Outcome.LOST -> c.enemy; else -> c.text },
    )
    Label(teller.outcome(outcome))
    val content = LocalContent.current
    if (view.taught.isNotEmpty()) Mark(Icon.LEARN, "New for you: " + row(view.taught.map { it.face }.distinct()), Modifier.padding(top = Space.tiny), c.special, Type.strong)
    view.gained.forEach { Happened(it.line(content)) }
    view.spoils?.forEach { Happened(it.line(content)) }
    if (view.shared) Label("Result ${view.fight.checksum().take(4).uppercase()}, the same for ${if (view.names.size > 2) "all" else "both"} of you.", style = Type.small, colour = c.quiet)
}

/** The rules in a few lines, what the player has learned for fights, and everything that happened so far. */
@Composable
private fun Explained(view: FightView, teller: Teller) {
    val c = LocalColours.current
    listOf(
        Icon.ATTACK to "On your turn you get a question. A right answer hits, a wrong one hardly does. Take your time.",
        Icon.STAR to "Right answers in a row hit harder and harder.",
        Icon.GUARD to "On its turn you read something quickly, mostly by typing how it sounds. In time, you block the blow. In the last third of the time, you block half of it.",
        Icon.BREAK to "The thin blue line is its balance. Right answers wear it down. When it is empty, it misses a turn.",
        Icon.LEARN to "Every fight teaches you a few new things. It shows them first, and asks a moment later.",
        Icon.AGAIN to "Whatever you got wrong comes back in the same fight, and again on the days when you would forget it.",
    ).forEach { (icon, text) -> Row(horizontalArrangement = Arrangement.spacedBy(Space.normal)) { IconMark(icon, c.primary); Label(text, Modifier.weight(1f)) } }
    val skills = view.fight.fighters[view.mySeat].loadout.skills
    if (skills.isNotEmpty()) {
        Heading("What you have learned")
        skills.forEach { s -> s.text(0).let { t -> Column { Label(t.label, style = Type.strong, colour = c.special); Label("${t.help}.", style = Type.small, colour = c.quiet) } } }
    }
    Heading("What happened")
    if (view.results.isEmpty()) Label(view.foe.story, colour = c.quiet)
    view.results.reversed().forEach { round -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { round.events.map(teller::line).filter { it.weight > 0 }.forEach { Happened(it) } } }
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
