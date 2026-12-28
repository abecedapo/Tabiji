package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.Light
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.PlaceView
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.world.Being
import io.github.abecedapo.tabiji.world.DayPart
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Place
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.Step
import io.github.abecedapo.tabiji.world.appearance

val DayPart.light: Light
    get() = when (this) {
        DayPart.MORNING -> Light.MORNING
        DayPart.DAY -> Light.DAY
        DayPart.EVENING -> Light.EVENING
        DayPart.NIGHT -> Light.NIGHT
    }

private const val PEOPLE = 1.42f

/** Where the hero is: the place above, and below it who is here, what can be done and where it goes on. */
@Composable
fun WorldScreen(state: GameState, controller: Controller, platform: Platform, wide: Boolean) {
    val hero = state.hero ?: return
    val place = controller.world.content.places[hero.place] ?: return
    val talking = state.talk != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = maxHeight * 0.48f
        if (wide) Column {
            // The whole place across the window, as in a fight, and below it two columns.
            Stage(state, controller, place, Modifier.fillMaxWidth().height(high))
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
                Row(Modifier.widthIn(max = 1080.dp).fillMaxHeight().padding(horizontal = Space.section), Arrangement.spacedBy(Space.section)) {
                    val column = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = Space.wide)
                    Column(column, Arrangement.spacedBy(Space.normal)) { if (talking) Spoken(state, controller) else About(state, hero, place, controller) }
                    Column(column, Arrangement.spacedBy(Space.normal)) { if (talking) Replies(state, controller, platform.showsKeys) else Ways(state, hero, place, controller) }
                }
            }
        } else {
            // While someone talks, the words need the room more than the place does.
            val picture = minOf(maxHeight * if (talking) 0.30f else 0.36f, maxWidth * 0.7f)
            Column {
                if (picture >= 90.dp) Stage(state, controller, place, Modifier.fillMaxWidth().height(picture))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.wide, vertical = Space.normal), Arrangement.spacedBy(Space.normal)) {
                    if (talking) { Spoken(state, controller); Replies(state, controller, platform.showsKeys) }
                    else { About(state, hero, place, controller); Ways(state, hero, place, controller) }
                }
            }
        }
    }
}

@Composable
private fun Stage(state: GameState, controller: Controller, place: Place, modifier: Modifier) {
    val hero = state.hero ?: return
    val art = LocalArt.current
    val content = controller.world.content
    val beings = controller.world.beings(hero).filter { it.x != null }
    val me = remember(art, hero.appearance) { art.figure(hero.appearance, content) }
    val friend = state.friend.letter?.friend?.takeIf { state.friendHere }
    val theirs = remember(art, friend?.appearance) { friend?.let { art.figure(it.appearance, content) } }
    val foe = controller.world.foe(hero)?.takeIf { it.step !in hero.doneSteps }
    val who = (beings.map { it.name } + listOfNotNull(foe?.name, friend?.name)).joinToString(", ")
    PlacePicture(
        place.scene, "${place.name}, ${state.now.part.title.lowercase()}.${if (who.isEmpty()) "" else " Here: $who."}", modifier,
        // A little to the left when two stand there, so nobody is cut off on a phone.
        top = 40f, middle = place.middle - if (theirs != null) 40f else 0f, dim = LocalColours.current.dark, light = state.now.part.light,
        actors = {
            beings.map { b -> Actor(b.art, b.x ?: 0f, if (b.person) 402f else 396f, b.scale, contact = if (b.person) 0.5f else 0.8f, lean = if (b.person) -14f else 0f, flip = b.flip) } +
                listOfNotNull(foe?.let { Actor(it.art, it.x, 408f, 1.38f, contact = 0.86f) }) +
                listOfNotNull(theirs?.let { Actor("", place.stand - 116f, 382f, PEOPLE, lean = -16f, figure = it) }) +
                Actor("", place.stand, 412f, PEOPLE, lean = -16f, figure = me)
        },
    ) { view -> beings.forEach { Spot(it, view) { controller.approach(it.id) } } }
}

/** People and things in the picture can be tapped. The list below says the same for everyone who cannot see it. */
@Composable
private fun BoxScope.Spot(being: Being, view: PlaceView, onClick: () -> Unit) {
    val height = (if (being.person) 124f else 90f) * being.scale
    val width = if (being.person) 90f * being.scale else 90f * being.scale
    Box(
        Modifier.offset(view.x((being.x ?: 0f) - width / 2), view.y(404f - height).coerceAtLeast(0.dp)).size((width * view.scale).dp, (height * view.scale).dp)
            .pointerInput(being.id) { detectTapGestures { onClick() } },
    )
}

@Composable
private fun About(state: GameState, hero: Hero, place: Place, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(place.name, style = Type.heading)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                Label(place.region, style = Type.small, colour = c.quiet)
                Mark(Icon.AWAY, state.now.part.title)
            }
        }
        IconAction(Icon.MAP, "Map", { controller.open(Screen.MAP) })
        IconAction(Icon.MORE, "Settings", { controller.open(Screen.MORE) })
    }
    state.friend.letter?.callsTo?.let { FriendCalls(state, controller) }
    if (state.canContinue && state.coop == null) Action("Continue the shared fight", controller::resume, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.ATTACK)
    world.next(hero)?.let { Next(it, place) }
    world.decision(hero)?.let { DecisionPanel(it, state, controller) }
    Label(place.text, colour = c.quiet)
    place.word?.let { id ->
        val word = world.content.words.getValue(id)
        WordRow(listOf(word), hero.reading) { controller.learn(word.id) }
    }
}

/** Who is here, what can be done and where it goes on. */
@Composable
private fun Ways(state: GameState, hero: Hero, place: Place, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    Column {
        world.beings(hero).forEachIndexed { i, b ->
            if (i > 0) Divide()
            Line({ Portrait(b) }, b.name, b.role, if (b.person) "Talk" else "Look") { controller.approach(b.id) }
        }
    }
    world.foe(hero)?.let { foe ->
        val first = foe.step !in hero.doneSteps
        Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
            if (state.hero?.friend != null) {
                Action(if (state.busy) "Connecting" else "Fight together", controller::fightTogether, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy, icon = Icon.TWO)
                Action(if (first) "Fight alone" else "Practise with it alone", controller::fightAlone, Modifier.fillMaxWidth(), icon = Icon.ATTACK)
            } else Action(if (first) "Face the ${foe.name}" else "Practise with the ${foe.name}", controller::fightAlone, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.ATTACK)
            Problem(state)
        }
    }
    if (place.finds.isNotEmpty()) {
        val open = world.canSearch(hero, state.now)
        Action("Search here", controller::search, Modifier.fillMaxWidth(), enabled = open, icon = Icon.SEARCH, note = if (open) null else "Come back in ${60 - (state.now.millis / 60_000).mod(60L)} min")
    }
    Column {
        Label("Go to", Modifier.padding(top = Space.tiny), Type.smallStrong, c.quiet)
        world.paths(hero).forEachIndexed { i, p ->
            if (i > 0) Divide()
            if (p.open) Entry(p.place.name, Icon.WALK, { controller.travel(p.place.id) }, note = if (p.known) null else "You have not been there yet")
            else Shut(p.place.name, p.place.closed ?: "Not yet. Follow your tasks first")
        }
    }
}

/** A way that is not open. It says why. */
@Composable
private fun Shut(name: String, why: String) = Row(Modifier.fillMaxWidth().heightIn(min = Sizes.main), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
    val c = LocalColours.current
    IconMark(Icon.LOCK, c.quiet)
    Column(Modifier.weight(1f)) {
        Label(name, style = Type.strong, colour = c.quiet)
        Label(why, style = Type.small, colour = c.quiet)
    }
}

/** A person or thing with what happens on a tap. */
@Composable
fun Line(picture: @Composable () -> Unit, name: String, note: String, does: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalColours.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(Shapes.field).clickable(role = Role.Button, onClickLabel = does, onClick = onClick),
        Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
    ) {
        picture()
        Column(Modifier.weight(1f)) {
            Label(name, style = Type.strong)
            Label(note, style = Type.small, colour = c.quiet)
        }
        if (does != null) Label(does, style = Type.smallStrong, colour = c.primary)
        IconMark(Icon.NEXT, c.quiet, size = 20.dp)
    }
}

/** The next task, always in the same place. */
@Composable
private fun Next(step: Step, here: Place) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
    val c = LocalColours.current
    IconMark(Icon.FLAG, c.special, size = 20.dp)
    Label(step.task, Modifier.weight(1f), Type.smallStrong, c.special)
    if (step.place == here.id) Label("Here", style = Type.small, colour = c.quiet)
}

@Composable
fun FriendCalls(state: GameState, controller: Controller) {
    val friend = state.friend.letter?.friend ?: return
    Panel(special = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
            Portrait(friend.appearance)
            Label("${friend.name} is waiting for you at the clearing.", Modifier.weight(1f), Type.strong)
        }
        Action(if (state.busy) "Connecting" else "Go and fight together", controller::answerCall, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy, icon = Icon.TWO)
        Problem(state)
    }
}

/** A choice that changes the story. A pair sees what the other one thinks and has to agree. */
@Composable
fun DecisionPanel(step: Step, state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    val choice = step.choice ?: return
    val c = LocalColours.current
    val mine = hero.votes[step.id]?.option
    val theirs = state.friend.letter?.votes?.firstOrNull { it.step == step.id }?.option
    val friend = hero.friend?.name
    Panel(special = true) {
        Label(choice.question, style = Type.strong)
        if (friend != null) Label(
            when {
                mine == null && theirs == null -> "You decide this together with $friend."
                mine == null -> "$friend has chosen already. You both have to agree."
                theirs == null -> "Waiting for $friend. After half a day your choice counts."
                theirs != mine -> "You want different things. Talk about it, each of you can still change."
                else -> "You agree."
            },
            style = Type.small, colour = c.quiet,
        )
        choice.options.forEach { o ->
            Column(
                Modifier.fillMaxWidth().clip(Shapes.field).background(if (mine == o.id) c.primary else c.background).border(1.5.dp, if (mine == o.id) c.primary else c.line, Shapes.field)
                    .clickable(role = Role.Button) { controller.decide(step.id, o.id) }.padding(Space.normal),
                Arrangement.spacedBy(2.dp),
            ) {
                val ink = if (mine == o.id) c.onPrimary else c.text
                Label(o.text, style = Type.strong, colour = ink)
                Label(o.note, style = Type.small, colour = if (mine == o.id) ink else c.quiet)
                if (friend != null && theirs == o.id) Label("$friend chose this", style = Type.smallStrong, colour = if (mine == o.id) ink else c.special)
            }
        }
    }
}

// ---- Talking

@Composable
private fun Spoken(state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    val at = state.talk ?: return
    val c = LocalColours.current
    val view = controller.world.view(hero, at, state.now)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Portrait(view.being, size = 52.dp)
        Column(Modifier.weight(1f)) {
            Label(view.being.name, style = Type.heading)
            Label(view.being.role, style = Type.small, colour = c.quiet)
        }
        IconAction(Icon.FALLEN, "Leave", controller::leaveTalk)
    }
    view.before?.let { Speech(it, style = Type.strong) }
    Speech(view.say)
    if (view.words.isNotEmpty()) {
        WordRow(view.words, hero.reading) { controller.learn(it.id) }
        if (hero.words.size < 4) Label("Tap a word to see what it means.", style = Type.small, colour = c.quiet)
    }
}

@Composable
private fun Replies(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val at = state.talk ?: return
    val view = controller.world.view(hero, at, state.now)
    Column(Modifier.padding(top = Space.small), Arrangement.spacedBy(Space.small)) {
        view.replies.forEachIndexed { i, r ->
            Action(
                r.text ?: if (hero.reading == Reading.NEW) r.word?.romaji.orEmpty() else "", { controller.answer(r.index) }, Modifier.fillMaxWidth(),
                word = r.word?.kana, key = if (keys) "${i + 1}" else null,
            )
        }
    }
}
