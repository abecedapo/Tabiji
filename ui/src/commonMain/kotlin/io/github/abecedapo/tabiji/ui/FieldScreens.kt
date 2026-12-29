package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.PlaceView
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

/** A picture of the place above, and what one does there below. Fishing, gathering and the big catch share it. */
@Composable
private fun Outside(
    title: String, onBack: () -> Unit, end: String?, place: Place, state: GameState, actors: (PlaceView) -> List<Actor>, content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= WideFrom
    val picture = if (wide) maxHeight * 0.44f else minOf(maxHeight * 0.30f, maxWidth * 0.62f)
    val width = if (wide) 720.dp else TextWidth
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = width)) {
            TopLine(title, onBack) { if (end != null) Label(end, style = Type.small, colour = LocalColours.current.quiet) }
        }
        if (picture >= 90.dp) PlacePicture(
            place.scene, place.name, Modifier.fillMaxWidth().height(picture), top = 60f, dim = LocalColours.current.dark, light = state.now.part.light, actors = actors,
        )
        Column(
            Modifier.weight(1f).widthIn(max = width).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.wide),
            Arrangement.spacedBy(Space.normal), content = content,
        )
    }
}

private const val PEOPLE = 1.42f

@Composable
private fun figureOf(hero: Hero) = LocalArt.current.let { art -> LocalContent.current.let { content -> remember(art, hero.appearance) { art.figure(hero.appearance, content) } } }

/** The hero at the water, and the float in it. */
@Composable
private fun atWater(hero: Hero, signal: Signal?, line: Line?): (PlaceView) -> List<Actor> {
    val me = figureOf(hero)
    return { view ->
        val x = view.centre + 96f
        listOfNotNull(
            when {
                line != null && !line.over -> Actor("float", x + if (line.act == Act.RUN) 30f else 0f, 372f, 1.0f, contact = 0.5f, lean = if (line.act == Act.REST) 0f else 30f)
                signal == Signal.QUIET -> Actor("float", x, 356f, 1.0f, contact = 0.5f)
                signal == Signal.NIBBLE -> Actor("float", x, 362f, 1.0f, contact = 0.8f, lean = 20f)
                // Under water: only the tip is left, as if seen from far away.
                signal == Signal.BITE -> Actor("float", x, 378f, 0.8f, contact = 1.6f, lean = 40f, fog = 0.55f)
                else -> null
            },
            Actor("", view.centre - 70f, 412f, PEOPLE, lean = -16f, figure = me),
        )
    }
}

// ---- Fishing

@Composable
fun FishingScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.fishing ?: return
    val place = controller.world.content.place(hero.place)
    Outside("Fishing", { controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.FISHING)}", place, state, atWater(hero, run.shown, run.line)) {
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
private fun Lesson() = Label("It runs: give line. It rests: pull. It shakes its head: hold still. The line tears when it is too tight, and the hook slips out when it is too loose.", style = Type.small, colour = LocalColours.current.quiet)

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
private fun Watch(act: Act, pulled: Pulled?) {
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
private fun Tension(line: Line, left: Boolean = true) {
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
private fun Hands(onHand: (Hand) -> Unit, keys: Boolean, chosen: Hand? = null) = Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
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
    if (name) Label("Your fish book has a line for it. Which one is it?", colour = c.quiet) else Label("Umi looks over your shoulder. Do you still know this?", colour = c.quiet)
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
    val figures = remember(art, looks) { looks.map { art.figure(it, content) } }
    Outside(run.master.name, controller::leaveFight, if (run.haul.over) null else "Turn ${line.turn}", place, state, { view ->
        val x = view.centre - 20f
        // They stand in the boat, so the boat is drawn last and hides their feet.
        figures.mapIndexed { i, f -> Actor("", if (figures.size == 1) x - 6f else x - 52f + 84f * i, 408f, PEOPLE, contact = 0f, figure = f) } + Actor("boat", x, 424f, 1.75f) +
            if (run.haul.over) emptyList() else listOf(Actor("float", x + 190f, 400f, 1.1f, contact = 0.6f, lean = if (line.act == Act.REST) 0f else 30f))
    }) {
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
        if (run.turns.isEmpty()) Label(if (run.table == null) "Umi's strongest line is in the water, and something down there is older than her. Read the water, and answer with the line." else run.master.text, colour = c.quiet)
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
    Outside("Gathering", { controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.GATHERING)}", content.place(walk.place), state, { view -> listOf(Actor("", view.centre - 120f + 70f * step, 412f, PEOPLE, lean = -16f, figure = me)) }) {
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
    Label("$have of $need", style = Type.smallStrong, colour = if (have >= need) c.party else c.warning, align = TextAlign.End)
}
