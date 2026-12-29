package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.world.Place
import io.github.abecedapo.tabiji.world.lives

/** The sheets of the map. */
private val Charts = linkedMapOf("river" to "River and hills", "valley" to "Sakura Valley", "coast" to "Salt Coast", "summit" to "Temple and ash")

/** Known places and the ways between them. A tap walks there, over as many places as it takes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapScreen(state: GameState, controller: Controller) = Page("Map", controller::back, 720.dp) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val content = controller.world.content
    val reachable = controller.world.reachable(hero)
    // What is known, and what one can see from there.
    val all = hero.known.mapNotNull { content.places[it] }.flatMap { p -> listOf(p) + p.paths.filter { !it.hidden || it.to in hero.known }.map { content.place(it.to) } }.distinctBy { it.id }
    val charts = Charts.keys.filter { id -> all.any { it.chart == id } }
    var chart by rememberSaveable { mutableStateOf(content.place(hero.place).chart) }
    val seen = all.filter { it.chart == chart }
    val friendAt = state.friend.letter?.friend?.takeIf { state.friendAwake }
    if (charts.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) { charts.forEach { id -> Pick(Charts.getValue(id), id == chart, { chart = id }) } }
    Label("Tap a place to walk there.", style = Type.small, colour = c.quiet)
    // Large letters do not fit between the places, a list is easier to read then.
    if (LocalDensity.current.fontScale >= 1.25f) return@Page Column {
        seen.forEachIndexed { i, p ->
            if (i > 0) Divide()
            val note = listOfNotNull(if (p.id == hero.place) "You are here" else null, friendAt?.takeIf { it.place == p.id }?.let { "${it.name} is here" }, p.closed).joinToString(". ")
            if (p.id in reachable) Entry(p.name, Icon.WALK, { controller.travel(p.id) }, note = note.ifEmpty { null })
            else Mark(if (p.id == hero.place) Icon.HERO else Icon.LOCK, if (p.id in hero.known || p.closed != null) "${p.name}. $note" else "Unknown", Modifier.heightIn(min = Sizes.main), if (p.id == hero.place) c.primary else c.quiet, Type.strong)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(540.dp).clip(Shapes.button).background(c.surface).border(1.5.dp, c.line, Shapes.button)) {
        val w = maxWidth
        val h = maxHeight
        val node = 48.dp
        // The labels need room below and beside the outermost places.
        fun x(p: Place) = 52.dp + (w - 104.dp) * (p.map[0] / 100f)
        fun y(p: Place) = 40.dp + (h - 104.dp) * (p.map[1] / 100f)
        Canvas(Modifier.fillMaxSize()) {
            seen.forEach { a ->
                a.paths.filter { it.to > a.id }.mapNotNull { path -> seen.firstOrNull { it.id == path.to } }.forEach { b ->
                    val both = a.id in hero.known && b.id in hero.known
                    drawLine(
                        c.line, Offset(x(a).toPx(), y(a).toPx()), Offset(x(b).toPx(), y(b).toPx()), 4.dp.toPx(), StrokeCap.Round,
                        if (both) null else PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 10.dp.toPx())),
                    )
                }
            }
        }
        val label = 120.dp
        // Names first, so that no name covers a place.
        seen.forEach { p ->
            val known = p.id in hero.known
            Column(Modifier.offset(x(p) - label / 2, y(p) + node / 2 + 2.dp).width(label), horizontalAlignment = Alignment.CenterHorizontally) {
                Label(if (known || p.closed != null) p.name else "Unknown", Modifier.clip(Shapes.bar).background(c.surface).padding(horizontal = 3.dp), if (p.id == hero.place) Type.smallStrong else Type.small, if (known) c.text else c.quiet, TextAlign.Center)
                if (friendAt?.place == p.id) Mark(Icon.TWO, friendAt.name, colour = c.special)
            }
        }
        seen.forEach { p ->
            val here = p.id == hero.place
            val known = p.id in hero.known
            val open = p.id in reachable
            val icon = when {
                here -> Icon.HERO
                p.closed != null -> Icon.LOCK
                !known -> Icon.HELP
                p.home && controller.world.lives(hero) -> Icon.HOUSE
                p.museum -> Icon.CASE
                controller.world.foe(hero.copy(place = p.id)) != null -> Icon.ATTACK
                p.spots.isNotEmpty() && "fishing" in hero.unlocked -> Icon.HOOK
                p.mine && "mining" in hero.unlocked -> Icon.PICK
                p.beasts.isNotEmpty() && "tracking" in hero.unlocked -> Icon.PAW
                p.kitchen && "cooking" in hero.unlocked || p.kettle && "brewing" in hero.unlocked -> Icon.POT
                p.station?.let { it.unlock in hero.unlocked } == true -> Icon.HAMMER
                else -> Icon.WALK
            }
            Box(
                Modifier.offset(x(p) - node / 2, y(p) - node / 2).size(node).clip(CircleShape).background(if (here) c.primary else if (known) c.field else c.surface).border(1.5.dp, if (here) c.primary else c.line, CircleShape)
                    .clickable(enabled = open, role = Role.Button, onClickLabel = "Walk there") { controller.travel(p.id) }
                    .semantics { contentDescription = p.name + if (here) ", you are here" else "" },
                Alignment.Center,
            ) { IconMark(icon, if (here) c.onPrimary else if (known) c.text else c.quiet, size = 22.dp) }
        }
    }
    seen.filter { it.closed != null }.forEach { Mark(Icon.LOCK, "${it.name}: ${it.closed}.") }
}
