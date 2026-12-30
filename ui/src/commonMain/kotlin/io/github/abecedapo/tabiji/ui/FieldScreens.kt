package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.PlaceView
import io.github.abecedapo.tabiji.art.RodTip
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.FishingRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.HaulRun
import io.github.abecedapo.tabiji.game.Pulled
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Act
import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Haul
import io.github.abecedapo.tabiji.rules.Line
import io.github.abecedapo.tabiji.rules.Signal
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.world.CRUMBS
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.Outdoors
import io.github.abecedapo.tabiji.world.Patch
import io.github.abecedapo.tabiji.world.Place
import io.github.abecedapo.tabiji.world.Walk
import io.github.abecedapo.tabiji.world.appearance
import io.github.abecedapo.tabiji.world.baits
import io.github.abecedapo.tabiji.world.growing
import io.github.abecedapo.tabiji.world.growth
import io.github.abecedapo.tabiji.world.harvest
import io.github.abecedapo.tabiji.world.rod
import kotlinx.coroutines.delay

/**
 * A picture of the place above, and what one does there below. Everything outside and under the hill shares it.
 * [side] is how things stand. On a computer it gets its own column, so that what one can do stays in sight.
 * [foot] stays at the bottom while everything above it moves, for screens with something long to read.
 */
@Composable
internal fun Outside(
    title: String, onBack: () -> Unit, end: String?, place: Place, state: GameState, actors: (PlaceView) -> List<Actor>, scene: String = place.scene,
    over: @Composable BoxScope.(PlaceView) -> Unit = {}, side: (@Composable ColumnScope.() -> Unit)? = null, foot: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= WideFrom
    val picture = if (wide) maxHeight * (if (foot != null) 0.32f else 0.44f) else if (foot != null) (if (maxHeight < 640.dp) 0.dp else maxHeight * 0.20f) else minOf(maxHeight * 0.30f, maxWidth * 0.62f)
    val split = wide && side != null
    // Very large letters need the room, so nothing is held in place then.
    val held = foot?.takeIf { LocalDensity.current.fontScale < 1.5f }
    val loose = foot.takeIf { held == null }
    val bottom: @Composable () -> Unit = { held?.let { Divide(); Column(Modifier.widthIn(max = TextWidth).fillMaxWidth().padding(horizontal = Space.wide, vertical = Space.small), Arrangement.spacedBy(Space.small), content = it) } }
    val width = if (split) 1080.dp else if (wide) 720.dp else TextWidth
    // A phone on its side: side by side, so that what one does stays in sight.
    if (maxWidth >= 600.dp && maxHeight < 520.dp) Row(Modifier.fillMaxSize()) {
        // With something long to read on the right, how things stand moves below the picture.
        val apart = foot != null && side != null
        Column(Modifier.weight(1f).fillMaxHeight()) {
            PlacePicture(scene, place.name, Modifier.fillMaxWidth().weight(if (apart) 0.42f else 1f), top = 60f, dim = LocalColours.current.dark, light = state.now.part.light, actors = actors, over = over)
            if (apart) Column(Modifier.weight(0.58f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.wide, vertical = Space.small), Arrangement.spacedBy(Space.small), content = side!!)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            TopLine(title, onBack) { if (end != null) Label(end, style = Type.small, colour = LocalColours.current.quiet) }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.wide).padding(bottom = Space.wide),
                Arrangement.spacedBy(Space.normal),
            ) { if (!apart) side?.invoke(this); content(); loose?.invoke(this) }
            bottom()
        }
    } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = width)) {
            TopLine(title, onBack) { if (end != null) Label(end, style = Type.small, colour = LocalColours.current.quiet) }
        }
        if (picture >= 90.dp) PlacePicture(
            scene, place.name, Modifier.fillMaxWidth().height(picture), top = 60f, dim = LocalColours.current.dark, light = state.now.part.light, actors = actors, over = over,
        )
        if (split) Row(Modifier.weight(1f).widthIn(max = width).fillMaxWidth().padding(horizontal = Space.section), Arrangement.spacedBy(Space.section)) {
            val column = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = Space.wide)
            Column(column, Arrangement.spacedBy(Space.normal), content = side!!)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = Space.wide), Arrangement.spacedBy(Space.normal)) { content(); loose?.invoke(this) }
                bottom()
            }
        } else Column(
            Modifier.weight(1f).widthIn(max = width).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.wide),
            Arrangement.spacedBy(Space.normal),
        ) { side?.invoke(this); content(); loose?.invoke(this) }
        if (!split) bottom()
    }
}

private const val PEOPLE = 1.42f

@Composable
internal fun figureOf(hero: Hero) = LocalArt.current.let { art -> LocalContent.current.let { content -> remember(art, hero.appearance) { art.figure(hero.appearance, content) } } }

/** Where somebody stands who fishes, and where the float swims. */
internal class Pier(view: PlaceView) {
    val hero = view.centre - minOf(view.visible / 2 - 84f, 170f)
    val float = minOf(hero + 250f, view.centre + view.visible / 2 - 60f)
}

/** The float. It dips a little when something nibbles, and only its tip is left when something bites. */
internal fun float(x: Float, y: Float, signal: Signal?, line: Line?): Actor? = when {
    line != null && !line.over -> Actor("float", x + if (line.act == Act.RUN) 40f else 0f, y + if (line.act == Act.SHAKE) 6f else 0f, 1.15f, contact = 1.4f, lean = if (line.act == Act.REST) 0f else -26f)
    signal == Signal.QUIET -> Actor("float", x, y, 1.15f, contact = 0.9f)
    signal == Signal.NIBBLE -> Actor("float", x + 6f, y + 8f, 1.15f, contact = 1.7f)
    signal == Signal.BITE -> Actor("float", x + 12f, y + 14f, 0.75f, contact = 2.8f, fog = 0.5f)
    else -> null
}

private val Ink = Color(0xFF2B2E3B)

/** From the tip of the rod down to the float. A tight line is straight. */
@Composable
internal fun BoxScope.Thread(view: PlaceView, x: Float, y: Float, float: Actor?, line: Line?) {
    if (float == null) return
    val (tipX, tipY) = RodTip.let { (a, b) -> x + (a - 64f) * PEOPLE to y + (b - 123f) * PEOPLE }
    Canvas(Modifier.fillMaxSize()) {
        val from = Offset(view.x(tipX).toPx(), view.y(tipY).toPx())
        val to = Offset(view.x(float.x).toPx(), view.y(float.y - 44f * float.scale).toPx())
        val sag = if (line == null) 40f else (100 - line.tension) * 0.6f
        val path = Path().apply { moveTo(from.x, from.y); quadraticTo((from.x + to.x) / 2, (from.y + to.y) / 2 + view.scale * sag * density, to.x, to.y) }
        drawPath(path, Ink, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Rods look different in the hand than in the bag. */
private fun Item.held() = if (id.startsWith("rod.sea")) "rod.held.sea" else if (id.startsWith("rod.oak")) "rod.held.oak" else "rod.held"

// ---- Fishing

@Composable
fun FishingScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.fishing ?: return
    val content = controller.world.content
    val place = content.place(hero.place)
    val art = LocalArt.current
    val rod = controller.world.rod(hero)?.held() ?: "rod.held"
    val me = remember(art, hero.appearance, rod) { art.figure(hero.appearance, content, rod) }
    val line = run.line?.takeIf { !it.over }
    Outside(
        "Fishing", { controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.FISHING)}", place, state, scene = place.shore ?: place.scene,
        actors = { view -> Pier(view).let { p -> listOfNotNull(Actor("", p.hero, 374f, PEOPLE, contact = 0f, figure = me), float(p.float, 412f, run.shown, line)) } },
        over = { view -> Pier(view).let { p -> Thread(view, p.hero, 374f, float(p.float, 412f, run.shown, line), line) } },
    ) {
        when {
            run.question != null -> Asked(state, run, controller, keys)
            run.landed -> Landed(hero, run, controller, keys)
            run.line != null -> {
                Watch(run.line.act, run.pulled)
                Tension(run.line)
                Hands(controller.field::hand, keys)
                if (hero.catches.size < 3) Lesson()
            }
            run.shown != null -> Waiting(state, run, controller, keys)
            else -> Choosing(state, hero, run, place, controller, keys)
        }
    }
}

/** Three sentences that are enough to land any fish. */
@Composable
internal fun Lesson() = Label("It runs: give line. It rests: pull. It shakes its head: hold still. The line tears when it is too tight, and the hook slips out when it is too loose.", style = Type.small, colour = LocalColours.current.quiet)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choosing(state: GameState, hero: Hero, run: FishingRun, place: Place, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    val content = world.content
    run.told?.let { Label(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.strong) }
    if (run.news.isNotEmpty()) Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.tiny)) { run.news.forEach { Happened(it.line(content)) } }
    Label("Where do you fish?", style = Type.smallStrong, colour = c.quiet)
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        place.spots.forEach { s -> Pick(s.name, run.spot == s.id, { controller.field.spot(s.id) }, Modifier.fillMaxWidth(), note = s.text) }
    }
    Label("What goes on the hook?", style = Type.smallStrong, colour = c.quiet)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Pick("Crumbs", run.bait == CRUMBS, { controller.field.bait(CRUMBS) })
        world.baits(hero).forEach { b -> Pick("${b.name}, ${hero.count(b.id)}", run.bait == b.id, { controller.field.bait(b.id) }) }
    }
    Action("Cast the line", controller.field::cast, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.HOOK, key = if (keys) "Enter" else null)
    Entry("Fish book", Icon.JOURNAL, { controller.open(Screen.BOOK) }, note = "${hero.catches.size} of ${content.fish.size} kinds. It says where each one hides")
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Pick("A bite waits for me", state.calm, { controller.field.calm(true) }, Modifier.weight(1f))
        Pick("A bite is short", !state.calm, { controller.field.calm(false) }, Modifier.weight(1f))
    }
    world.rod(hero)?.let { Label("You fish with: ${it.name.lowercase()}.", style = Type.small, colour = c.quiet) }
}

/** The float says everything: in the picture, in words, and as a small knock in the hand. */
@Composable
private fun Waiting(state: GameState, run: FishingRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val signal = run.shown ?: return
    val touch = LocalHapticFeedback.current
    LaunchedEffect(run.cast, run.signal) {
        if (signal != Signal.QUIET) touch.performHapticFeedback(if (signal == Signal.BITE) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        if (state.calm) return@LaunchedEffect
        delay(if (signal == Signal.BITE) run.cast!!.window.toLong() else if (signal == Signal.NIBBLE) 700L else 1100L + 300L * ((run.cast!!.seed ushr run.signal) and 3))
        controller.field.wait(run.signal)
    }
    Label(
        when (signal) { Signal.QUIET -> "The float lies still."; Signal.NIBBLE -> "The float trembles."; Signal.BITE -> "The float goes under!" },
        Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, Type.title, if (signal == Signal.BITE) c.special else c.text,
    )
    Action("Pull the hook", controller.field::hook, Modifier.fillMaxWidth().heightIn(min = 72.dp), Emphasis.MAIN, icon = Icon.HOOK, key = if (keys) "Enter" else null)
    if (state.calm) Action("Wait", { controller.field.wait(run.signal) }, Modifier.fillMaxWidth(), key = if (keys) "2" else null)
    Label("It may tremble a few times first. Pull when it goes under, not before.", style = Type.small, colour = c.quiet)
}

/** What the fish does now, and what the last answer led to. */
@Composable
internal fun Watch(act: Act, pulled: Pulled?) {
    val c = LocalColours.current
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
        IconMark(when (act) { Act.RUN -> Icon.SWEEP; Act.REST -> Icon.AWAY; Act.SHAKE -> Icon.CLAW }, c.special)
        Label(when (act) { Act.RUN -> "It runs for open water."; Act.REST -> "It rests for a moment."; Act.SHAKE -> "It shakes its head." }, style = Type.heading)
    }
    pulled?.let { Label(it.text, style = Type.small, colour = c.quiet) }
}

private val Pulled.text: String
    get() = when (act) {
        Act.RUN -> when (hand) { Hand.PULL -> "You pulled against it, and the line began to sing."; Hand.HOLD -> "You held against it. The line got tighter."; Hand.GIVE -> "You let it run, and it took some line." }
        Act.REST -> when (hand) { Hand.PULL -> "It rested, and you brought it closer."; Hand.HOLD -> "Both of you rested."; Hand.GIVE -> "It did not want any line. Now the hook sits loose." }
        Act.SHAKE -> when (hand) { Hand.PULL -> "You pulled while it shook its head. That was close."; Hand.HOLD -> "You held still, and it gave in a little."; Hand.GIVE -> "It shook its head on a loose line." }
    }

@Composable
internal fun Tension(line: Line, left: Boolean = true) {
    val c = LocalColours.current
    val tight = line.tension >= Angling.TIGHT
    val loose = line.tension <= Angling.SLACK
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Meter("Line", line.tension, 100, if (tight || loose) c.enemy else c.party)
        Label(if (tight) "Very tight. It can tear." else if (loose) "Very loose. The hook can slip out." else "Firm. That is how it should be.", style = Type.small, colour = if (tight || loose) c.enemy else c.quiet)
        if (left) Meter("Way", line.whole - line.left.coerceAtMost(line.whole), line.whole, c.stance)
    }
}

@Composable
internal fun Hands(onHand: (Hand) -> Unit, keys: Boolean, chosen: Hand? = null) = Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
    Hand.entries.forEachIndexed { i, hand ->
        Action(
            when (hand) { Hand.PULL -> "Pull"; Hand.HOLD -> "Hold"; Hand.GIVE -> "Give line" }, { onHand(hand) }, Modifier.weight(1f).fillMaxHeight(), Emphasis.MAIN,
            enabled = chosen == null || chosen == hand, chosen = chosen == hand, icon = when (hand) { Hand.PULL -> Icon.LEFT; Hand.HOLD -> Icon.GUARD; Hand.GIVE -> Icon.RIGHT }, tall = true, key = if (keys) "${i + 1}" else null,
        )
    }
}

@Composable
private fun Landed(hero: Hero, run: FishingRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val content = controller.world.content
    val cast = run.cast ?: return
    val item = content.item(cast.fish.id)
    val best = hero.catches[cast.fish.id]?.best
    Row(horizontalArrangement = Arrangement.spacedBy(Space.wide), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 96.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
            Label(item.name, style = Type.title)
            Label("${cast.size} cm" + if (best == null) "" else if (cast.size > best) ", your longest so far" else ", your longest had $best", colour = c.quiet)
            if (best == null) Mark(Icon.STAR, "New in your book", colour = c.special, style = Type.strong)
        }
    }
    Label(item.text)
    run.told?.let { Label(it, colour = c.warning) }
    Action("Keep it", { controller.field.land(keep = true) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.BAG, note = item.use, key = if (keys) "1" else null)
    Action("Let it go", { controller.field.land(keep = false) }, Modifier.fillMaxWidth(), note = "It counts for your book, and teaches you a little more", key = if (keys) "2" else null)
}

/** Umi's fish book asks for a name, or somebody on the bank has a question. It costs nothing to be wrong. */
@Composable
private fun ColumnScope.Asked(state: GameState, run: FishingRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val q = run.question ?: return
    val name = q.card == io.github.abecedapo.tabiji.game.FieldDesk.NAME
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.tiny)) { run.news.forEach { Happened(it.line(controller.world.content)) } }
    Divide()
    if (name) Label("Your fish book has a line for it. Which one is it?", colour = c.quiet) else Label("${if (controller.world.content.place(state.hero!!.place).chart == "river") "Umi" else "Somebody"} looks over your shoulder. Do you still know this?", colour = c.quiet)
    Prompt(q)
    if (run.verdict?.good == false) Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, special = true) {
        Label("Not quite", style = Type.strong)
        run.verdict.tell?.let { Label(it) }
    } else Options(q, run.verdict != null, keys) { controller.field.answer(it) }
    if (run.verdict == null) Label("You have the fish either way. A right answer teaches you a little more.", style = Type.small, colour = c.quiet)
    else Action("Go on", controller.field::goOn, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
}

// ---- The master of the lake

@Composable
fun HaulScreen(state: GameState, controller: Controller, keys: Boolean) {
    val run = state.haul ?: return
    val hero = state.hero ?: return
    val c = LocalColours.current
    val content = controller.world.content
    val place = content.masters.getValue(run.master.id).first
    val friend = run.table?.members?.firstOrNull { it.seat != run.seat }?.name ?: "Your friend"
    val line = run.haul.line
    val art = LocalArt.current
    val looks = run.table?.members?.sortedBy { it.seat }?.mapNotNull { it.fighter?.appearance } ?: listOf(hero.appearance)
    // Whoever holds the line has the rod.
    val figures = remember(art, looks, run.haul.holder) { looks.mapIndexed { i, who -> art.figure(who, content, "rod.held.oak".takeIf { i == run.haul.holder }) } }
    fun boat(view: PlaceView) = view.centre - minOf(view.visible / 2 - 130f, 150f)
    fun seat(view: PlaceView, i: Int) = if (figures.size == 1) boat(view) - 6f else boat(view) - 52f + 84f * i
    fun float(view: PlaceView) = if (run.haul.over) null else float(boat(view) + 262f, 428f, null, line)
    Outside(
        run.master.name, controller::leaveFight, if (run.haul.over) null else "Turn ${line.turn}", place, state, scene = run.master.scene,
        // They stand in the boat, so the boat is drawn last and hides their feet.
        actors = { view -> figures.mapIndexed { i, f -> Actor("", seat(view, i), 408f, PEOPLE, contact = 0f, figure = f) } + Actor("boat", boat(view), 424f, 1.75f) + listOfNotNull(float(view)) },
        over = { view -> if (!run.haul.over) Thread(view, seat(view, run.haul.holder), 408f, float(view), line) },
    ) {
        when (run.table?.trouble) {
            Trouble.GONE -> Mark(Icon.AWAY, "This attempt no longer exists on the server.", colour = c.error)
            Trouble.DISAGREEMENT -> Mark(Icon.AWAY, "The two devices disagree. Please report it.", colour = c.error)
            Trouble.RECONNECTING -> Mark(Icon.AWAY, "No connection. Your choice is saved.", colour = c.warning)
            else -> if (run.table?.members?.any { it.seat != run.seat && it.idleSeconds >= 12 } == true && !run.haul.over) Mark(Icon.AWAY, "$friend is away. You can wait, or leave and try it alone.", colour = c.warning)
        }
        if (run.haul.over) {
            Label(if (run.haul.landed) "It came up" else "Not this time", style = Type.title, colour = if (run.haul.landed) c.party else c.special)
            Label(if (run.haul.landed) run.master.won else run.master.lost)
            state.spoils.forEach { Happened(it.line(content)) }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action("Back", controller::leaveFight, Modifier.weight(1f), if (run.table != null) Emphasis.MAIN else Emphasis.NORMAL)
                if (run.table == null) Action("Try again", controller::haulAlone, Modifier.weight(1f), Emphasis.MAIN)
            }
            return@Outside
        }
        if (run.turns.isEmpty()) Label(if (run.table == null) run.master.text.substringBefore(" Two people") + " Read the water, and answer with the line." else run.master.text, colour = c.quiet)
        val last = run.turns.lastOrNull()?.let { Pulled(it.act, it.hand) }
        if (run.table != null) Mark(if (run.holds) Icon.HOOK else Icon.EYE, if (run.holds) "You hold the line. $friend sees the water." else "You see the water. $friend holds the line.", colour = c.special, style = Type.strong)
        if (run.watches) Watch(line.act, last) else {
            Label("Ask $friend what it does.", style = Type.heading)
            last?.let { Label(it.text, style = Type.small, colour = c.quiet) }
        }
        if (run.holds) {
            Tension(line)
            Hands(controller::haul, keys, run.table?.myMove?.toIntOrNull()?.let(Hand.entries::getOrNull))
        } else Label("Tell $friend: is it running, resting, or shaking its head? Only $friend knows how tight the line is.", colour = c.quiet)
        Lesson()
        if (run.table != null) Label("In ${Haul.SHIFT - (line.turn - 1) % Haul.SHIFT} " + (if ((line.turn - 1) % Haul.SHIFT == Haul.SHIFT - 1) "turn" else "turns") + " you change places.", style = Type.small, colour = c.quiet)
    }
}

// ---- Gathering

@Composable
fun GatheringScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.gathering ?: return
    val walk = run.walk
    val c = LocalColours.current
    val world = controller.world
    val content = world.content
    val me = figureOf(hero)
    val step = minOf(walk.stop, Walk.STOPS)
    Outside("Gathering", { controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.GATHERING)}", content.place(walk.place), state, { view -> listOf(Actor("", view.centre - 190f + 95f * step, 412f, PEOPLE, lean = -16f, figure = me)) }) {
        if (walk.found.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { walk.found.forEach { (id, n) -> ItemPicture(content.item(id), size = 48.dp, count = n) } }
        walk.told?.let { Label(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.strong) }
        run.news.filter { it.line(content).weight > 1 }.forEach { Happened(it.line(content)) }
        val at = walk.at?.let { content.patches.getValue(it).second }
        when {
            at != null && walk.rightFirst != null -> Twins(at, walk.rightFirst!!, controller, keys)
            at != null -> Amount(hero, at, state, controller, keys)
            walk.over -> {
                Label(if (walk.found.isEmpty()) "Nothing grows here right now" else "The basket is full enough", style = Type.heading)
                Label(if (world.growing(hero, state.now).isEmpty()) "Everything here needs time to grow back." else "There is still something left. You can walk once more, or let it grow.", colour = c.quiet)
                Action("Done", { controller.open(Screen.WORLD) }, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
                if (world.growing(hero, state.now).isNotEmpty()) Action("Walk once more", controller.field::openGathering, Modifier.fillMaxWidth(), icon = Icon.AGAIN)
            }
            else -> {
                Label("Stop $step of ${Walk.STOPS}. What do you follow?", style = Type.smallStrong, colour = c.quiet)
                Column {
                    walk.offers.map { content.patches.getValue(it).second }.forEachIndexed { i, p ->
                        if (i > 0) Divide()
                        val known = "patch.${p.id}" in hero.seen
                        Line(
                            { if (known) ItemPicture(content.item(p.item), size = 48.dp) else IconMark(Icon.SEARCH, c.special, Modifier.padding(12.dp)) },
                            if (known) content.item(p.item).name else p.hint, if (known) "${p.hint}. ${full(world.growth(hero, p.id, state.now))}" else "You have not looked there yet", if (keys) "${i + 1}" else null,
                        ) { controller.field.approach(p.id) }
                    }
                }
            }
        }
    }
}

private fun full(left: Int) = when (left) { Outdoors.FULL -> "Fully grown"; 2 -> "Nearly grown back"; else -> "Still small" }

@Composable
private fun Twins(patch: Patch, rightFirst: Boolean, controller: Controller, keys: Boolean) {
    val twin = patch.twin ?: return
    Label("Two kinds grow side by side", style = Type.heading)
    Label("Look twice. Which one goes into the basket?", colour = LocalColours.current.quiet)
    (if (rightFirst) listOf(twin.right, twin.wrong) else listOf(twin.wrong, twin.right)).forEachIndexed { i, text ->
        Pick(if (i == 0) "The left one" else "The right one", false, { controller.field.tell(i == 0) }, Modifier.fillMaxWidth(), note = text + if (keys) "  (${i + 1})" else "")
    }
}

@Composable
private fun Amount(hero: Hero, patch: Patch, state: GameState, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val item = controller.world.content.item(patch.item)
    val (some, all) = controller.world.harvest(hero, patch.id, state.now)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.wide), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 72.dp)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.heading)
            Label(item.use, style = Type.small, colour = c.quiet)
        }
    }
    Label("How much do you take?", style = Type.smallStrong, colour = c.quiet)
    Action(
        "Leave enough", { controller.field.pick(all = false) }, Modifier.fillMaxWidth(), if (some > 0) Emphasis.MAIN else Emphasis.NORMAL, enabled = some > 0,
        note = if (some > 0) "Take $some. It is full again in two days" else "Too little has grown back to share", key = if (keys) "1" else null,
    )
    Action("Take everything", { controller.field.pick(all = true) }, Modifier.fillMaxWidth(), note = "Take $all. Then nothing grows here for ${Outdoors.BARE} days", key = if (keys) "2" else null)
    Label("A day here lasts one hour.", style = Type.small, colour = c.quiet)
}

/** An item and how many of it one has, out of how many are needed. */
@Composable
fun Stock(item: Item, have: Int, need: Int, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
    val c = LocalColours.current
    ItemPicture(item, size = 44.dp)
    Label(item.name, Modifier.weight(1f))
    IconMark(if (have >= need) Icon.CHECK else Icon.FALLEN, if (have >= need) c.party else c.warning, size = Sizes.smallIcon)
    Column(horizontalAlignment = Alignment.End) {
        Label("$need needed", style = Type.smallStrong, colour = if (have >= need) c.party else c.warning, align = TextAlign.End)
        Label("you have $have", style = Type.small, colour = c.quiet, align = TextAlign.End)
    }
}
