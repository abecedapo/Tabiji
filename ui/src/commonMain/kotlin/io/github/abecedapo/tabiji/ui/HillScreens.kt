package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DigRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.HuntRun
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.DigEnd
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.Ground
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Pot
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Shot
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stalk
import io.github.abecedapo.tabiji.rules.StalkEnd
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Wind
import io.github.abecedapo.tabiji.world.Dish
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.WOOD
import io.github.abecedapo.tabiji.world.enough
import io.github.abecedapo.tabiji.world.filled
import io.github.abecedapo.tabiji.world.orders
import io.github.abecedapo.tabiji.world.pay
import io.github.abecedapo.tabiji.world.pick
import io.github.abecedapo.tabiji.world.rested
import io.github.abecedapo.tabiji.world.stock
import io.github.abecedapo.tabiji.world.trailsLeft

private const val PEOPLE = 1.42f

/** What just happened, told to everyone who cannot see it as well. */
@Composable
private fun Told(text: String) = Label(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.strong)

// ---- A shaft

@Composable
fun DiggingScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.digging
    val place = controller.world.content.place(hero.place)
    val me = figureOf(hero)
    Outside(
        run?.let { controller.world.content.veins.getValue(it.vein).second.name } ?: "Veins", controller::back, "Level ${hero.skill(Skill.MINING)}", place, state, scene = if (run == null) place.scene else controller.world.content.caves.first().scene,
        actors = { view ->
            if (run == null) listOf(Actor("", place.stand, 412f, PEOPLE, lean = -16f, figure = me))
            else listOf(Actor("rock-b", view.centre + 150f, 410f, 2.1f, variant = "slate", contact = 0.9f), Actor("cart.mine", view.centre - 190f, 398f, 1.3f, contact = 0.9f), Actor("", view.centre - 20f, 412f, PEOPLE, lean = -16f, figure = me))
        },
        side = if (run == null || run.shaft.over) null else ({ ShaftNow(run, controller) }),
    ) {
        if (run == null) Veins(state, hero, controller, keys)
        else if (run.shaft.over) Surfaced(state, run, controller, keys)
        else InShaft(hero, run, controller, keys)
    }
}

@Composable
private fun Veins(state: GameState, hero: Hero, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    val pick = world.pick(hero)
    if (pick == null) return Label("You need a pick in your bag. Tetsu can make one at his forge.", colour = c.warning)
    Label("Where do you dig?", style = Type.heading)
    world.content.place(hero.place).veins.forEachIndexed { i, v ->
        val low = hero.skill(Skill.MINING) < v.skill
        val rested = world.rested(hero, v.id, state.now)
        Action(
            v.name, { controller.field.openDig(v.id) }, Modifier.fillMaxWidth(), enabled = !low && rested, icon = if (low) Icon.LOCK else Icon.PICK, key = if (keys) "${i + 1}" else null,
            note = if (low) "From mining level ${v.skill} on. ${v.text}" else if (!rested) "The dust has to settle. Try again in ${quarterLeft(state)} min" else v.text,
        )
    }
    Label("Your pick: ${pick.name}. Every vein rests for a quarter of an hour after you were in it.", style = Type.small, colour = c.quiet)
}

/** Minutes until veins and trails are ready again. */
internal fun quarterLeft(state: GameState): Long = 15 - (state.now.millis / 60_000).mod(15L)

@Composable
private fun ShaftNow(run: DigRun, controller: Controller) {
    val c = LocalColours.current
    val content = controller.world.content
    val s = run.shaft
    val danger = s.firm <= s.worst
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Meter("Ceiling", s.firm, 100, if (danger) c.enemy else c.party)
        Label(
            if (danger) "It creaks. The next swing can bring it down, and half of the find would stay below." else "The next swing takes ${s.rock.low + 2 * s.depth} to ${s.worst} from it. ${s.rock.title}.",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (danger) Type.smallStrong else Type.small, if (danger) c.enemy else c.quiet,
        )
        Mark(Icon.LAMP, "The lamp lasts for ${s.light} more ${if (s.light == 1) "stroke" else "strokes"}", colour = if (s.light <= 2) c.warning else c.quiet)
    }
    Found(run, controller, if (s.depth == 0) "Every swing brings one layer to light." else if (s.found.isEmpty()) "Nothing but rock so far." else null)
    if (s.ahead.isNotEmpty()) Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
        Label("You hear:", style = Type.small, colour = c.quiet)
        s.ahead.forEach { id ->
            if (id == null) Box(Modifier.size(48.dp).clip(Shapes.field).border(1.5.dp, c.line, Shapes.field).semantics { contentDescription = "bare rock" }, Alignment.Center) { IconMark(Icon.STONE, c.quiet) }
            else ItemPicture(content.item(id), Modifier.semantics { contentDescription = content.item(id).name }, size = 48.dp)
        }
    }
}

@Composable
private fun InShaft(hero: Hero, run: DigRun, controller: Controller, keys: Boolean) {
    val s = run.shaft
    Action("Swing the pick", { controller.field.stroke(Stroke.SWING) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.PICK, key = if (keys) "1" else null)
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
        Action("Tap the wall", { controller.field.stroke(Stroke.TAP) }, Modifier.weight(1f).fillMaxHeight(), note = if (s.free) "Hear three layers, free this time" else "Hear three layers", key = if (keys) "2" else null)
        val wood = hero.count(WOOD)
        Action("Set a prop", { controller.field.stroke(Stroke.PROP) }, Modifier.weight(1f).fillMaxHeight(), enabled = wood > 0 && s.firm < 100, note = if (wood > 0) "Ceiling +${Digging.PROP}, you have $wood wood" else "You have no oak wood", key = if (keys) "3" else null)
    }
    Action("Climb out", controller.field::climb, Modifier.fillMaxWidth(), icon = Icon.ABOVE, note = if (s.found.isEmpty()) null else "With everything you found", key = if (keys) "4" else null)
}

@Composable
private fun Found(run: DigRun, controller: Controller, empty: String?) {
    val found = run.shaft.found.groupingBy { it }.eachCount()
    if (found.isEmpty()) { empty?.let { Label(it, colour = LocalColours.current.quiet) }; return }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { found.forEach { (id, n) -> controller.world.content.item(id).let { ItemPicture(it, Modifier.semantics { contentDescription = "${it.name}, $n" }, size = 52.dp, count = n) } } }
}

@Composable
private fun Surfaced(state: GameState, run: DigRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val s = run.shaft
    Label(when (s.end!!) { DigEnd.OUT -> "Back in the light"; DigEnd.DARK -> "The lamp went out"; DigEnd.BURIED -> "The ceiling came down" }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.title, if (s.end == DigEnd.BURIED) c.enemy else c.party)
    Label(
        when (s.end!!) {
            DigEnd.OUT -> if (s.found.isEmpty()) "Nothing this time, but nobody is hurt." else "You climb out in good time."
            DigEnd.DARK -> "You feel your way back along the wall, with everything you found."
            DigEnd.BURIED -> "You are out, white with dust. Half of the find is not."
        },
    )
    run.news.forEach { Happened(it.line(controller.world.content)) }
    Action("Done", controller::back, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
    if (state.hero?.let { h -> controller.world.content.place(h.place).veins.any { controller.world.rested(h, it.id, state.now) && h.skill(Skill.MINING) >= it.skill } } == true) Action("Another vein", controller.field::openVeins, Modifier.fillMaxWidth(), icon = Icon.AGAIN)
}

// ---- Behind an animal

private fun scaleOf(id: String) = when (id) { "hare" -> 0.72f; "pheasant" -> 0.80f; "serow" -> 1.20f; else -> 1.35f }

@Composable
fun TrackingScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.hunt ?: return
    val place = controller.world.content.place(hero.place)
    val stalk = run.stalk
    val me = figureOf(hero)
    Outside(
        "Tracking", { controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.TRACKING)}", place, state,
        actors = { view ->
            val left = view.centre - minOf(view.visible / 2 - 90f, 230f)
            // It stands in the mist as long as it is far away.
            val seen = stalk != null && stalk.end != StalkEnd.FLED && stalk.end != StalkEnd.GONE
            listOfNotNull(
                Actor("", left, 412f, PEOPLE, lean = -16f, figure = me),
                if (seen) Actor(run.trail.quarry.art, minOf(left + 120f + 62f * stalk.distance, view.centre + view.visible / 2 - 72f * scaleOf(run.trail.quarry.id)), 404f, scaleOf(run.trail.quarry.id), contact = 0.7f, fog = (stalk.distance * 0.07f).coerceIn(0f, 0.45f)) else null,
            )
        },
        side = if (stalk == null || stalk.over) null else ({ Around(run, stalk) }),
    ) {
        when {
            stalk == null -> Signs(run, controller, keys)
            stalk.over -> Home(state, run, stalk, controller, keys)
            else -> Closer(stalk, controller, keys)
        }
    }
}

@Composable
private fun Signs(run: HuntRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val q = run.trail.quarry
    Label("Two trails, one animal", style = Type.heading)
    Label("One of them is fresh. Following the old one costs you light.", colour = c.quiet)
    (if (run.trail.freshFirst) listOf(q.fresh, q.old) else listOf(q.old, q.fresh)).forEachIndexed { i, text ->
        Pick(if (i == 0) "The left trail" else "The right trail", false, { controller.field.sign(i == 0) }, Modifier.fillMaxWidth(), note = text + if (keys) "  (${i + 1})" else "")
    }
}

@Composable
private fun Around(run: HuntRun, s: Stalk) {
    val c = LocalColours.current
    val q = run.trail.quarry
    if (s.turn == 0) Label((if (run.right) "That is the fresh one. " else "That one was old, and you lose some light. ") + q.tell, colour = if (run.right) c.text else c.warning)
    else run.moved?.let { m ->
        Told(
            when (m) {
                Move.STEP -> if (s.alert >= 70) "One step, and it lifts its head." else "One step closer."
                Move.WAIT -> if (s.alert <= 15) "You wait. It has forgotten you." else "You wait, and it calms down a little."
                else -> "You go round it, and the wind follows you."
            },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Label(q.name, Modifier.weight(1f), Type.heading)
        Label(if (s.distance == 1) "1 step away" else "${s.distance} steps away", style = Type.strong, colour = c.special)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Meter("Alert", s.alert, 100, if (s.alert >= 70) c.enemy else if (s.alert >= 40) c.warning else c.party)
        Label("At 100 it runs. ${s.light - s.turn} ${if (s.light - s.turn == 1) "move" else "moves"} until it is gone.", style = Type.small, colour = c.quiet)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Mark(Icon.WIND, s.wind.title + when { s.later == s.wind -> "."; s.later == Wind.AWAY -> ", and it is getting better."; s.later == Wind.TOWARDS -> ", and it turns to your back."; else -> ", and it is turning." }, colour = if (s.wind == Wind.TOWARDS) c.enemy else c.text)
        Mark(Icon.WALK, "In front of you: ${s.ground.title.lowercase()}. " + when (s.ground) { Ground.MOSS -> "Quiet to walk on."; Ground.LEAVES -> "It will hear you."; Ground.OPEN -> "It will see you." }, colour = c.text)
        Mark(Icon.EYE, "A shot from here " + when (s.chance) { Shot.CLEAN -> "would be clean."; Shot.FAIR -> "would hit, but spoil some of it."; Shot.POOR -> "would hardly be worth it."; Shot.MISSED -> "would miss." }, colour = if (s.chance == Shot.CLEAN) c.party else c.text)
    }
}

@Composable
private fun Closer(s: Stalk, controller: Controller, keys: Boolean) {
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
        val part = Modifier.weight(1f).fillMaxHeight()
        Action("Step", { controller.field.move(Move.STEP) }, part, Emphasis.MAIN, tall = true, icon = Icon.WALK, key = if (keys) "1" else null)
        Action("Wait", { controller.field.move(Move.WAIT) }, part, tall = true, icon = Icon.AWAY, key = if (keys) "2" else null)
        Action("Go round", { controller.field.move(Move.CIRCLE) }, part, tall = true, icon = Icon.WIND, key = if (keys) "3" else null)
    }
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
        Action("Shoot", { controller.field.move(Move.SHOOT) }, Modifier.weight(1f).fillMaxHeight(), enabled = s.chance != Shot.MISSED, icon = Icon.ATTACK, key = if (keys) "4" else null)
        Action("Only look", { controller.field.move(Move.LOOK) }, Modifier.weight(1f).fillMaxHeight(), enabled = s.near, icon = Icon.EYE, note = if (s.near) "You learn the most" else "From 2 steps away", key = if (keys) "5" else null)
    }
}

@Composable
private fun Home(state: GameState, run: HuntRun, s: Stalk, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val q = run.trail.quarry
    val good = s.end == StalkEnd.WATCHED || s.end == StalkEnd.SHOT
    Label(when (s.end!!) { StalkEnd.SHOT -> if (s.shot == Shot.CLEAN) "A clean shot" else "It is yours"; StalkEnd.WATCHED -> "It never saw you"; StalkEnd.FLED -> "It is gone"; StalkEnd.GONE -> "The light is gone" }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.title, if (good) c.party else c.special)
    Label(
        when (s.end!!) {
            StalkEnd.SHOT -> when (s.shot) { Shot.CLEAN -> "It did not notice anything. Nothing is wasted."; Shot.FAIR -> "Not the best shot. Some of it is spoiled."; else -> "A bad shot. Most of it is spoiled." }
            StalkEnd.WATCHED -> "You see how it breathes and which way its ears turn. Then you go, without a sound. ${q.about}"
            StalkEnd.FLED -> if (run.moved == Move.SHOOT) "The shot went past it, and the forest is empty." else "One jump, and only the ferns still move. ${q.about}"
            StalkEnd.GONE -> "While you were waiting, it finished its meal and walked away."
        },
    )
    run.news.forEach { Happened(it.line(controller.world.content)) }
    Action("Done", { controller.open(Screen.WORLD) }, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
    if (state.hero?.let { controller.world.trailsLeft(it, state.now) > 0 } == true) Action("Follow another trail", controller.field::openHunt, Modifier.fillMaxWidth(), icon = Icon.AGAIN)
}

// ---- The kitchen

@Composable
fun KitchenScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.kitchen
    val place = controller.world.content.place(hero.place)
    val me = figureOf(hero)
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val dish = chosen?.let(controller.world.content.dishes::get)
    val pot = run.pot
    Outside(
        if (place.home) "Your hearth" else "Fumi's kitchen", { if (pot == null && run.made == null && dish != null) chosen = null else controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.COOKING)}", place, state,
        actors = { listOf(Actor("", place.stand, 412f, PEOPLE, lean = -16f, figure = me)) },
        side = if (pot == null || run.made != null) null else ({ PotNow(hero, pot, controller) }),
    ) {
        when {
            run.made != null -> Served(state, controller, keys) { chosen = null }
            pot != null -> OnFire(pot, controller, keys)
            dish != null -> Ingredients(hero, dish, controller, keys)
            else -> {
                Label("What do you cook?", style = Type.heading)
                Column {
                    controller.world.content.dishes.values.forEachIndexed { i, d ->
                        if (i > 0) Divide()
                        val can = d.choose.any { controller.world.enough(hero, d, it) }
                        Line(
                            { ItemPicture(controller.world.content.item(d.choose.first().makes), size = 48.dp, count = d.count) }, d.name,
                            if (can) "You have everything for it" else "Something is missing", null,
                        ) { chosen = d.id }
                    }
                }
            }
        }
    }
}

@Composable
private fun Ingredients(hero: Hero, dish: Dish, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val content = controller.world.content
    var picked by rememberSaveable(dish.id) { mutableStateOf((dish.choose.firstOrNull { controller.world.enough(hero, dish, it) } ?: dish.choose.first()).item) }
    val main = dish.choose.first { it.item == picked }
    val makes = content.item(main.makes)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(makes, size = 72.dp, count = dish.count)
        Column(Modifier.weight(1f)) {
            Label(makes.name, style = Type.heading)
            Label(makes.use, style = Type.small, colour = c.quiet)
        }
    }
    val lines = makes.bonus.lines()
    if (lines.isNotEmpty()) Label(lines.joinToString(", ") { (name, n) -> "$name +$n" } + " in normal quality, for an hour or until the next fight.", style = Type.small, colour = c.quiet)
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) { dish.needs.forEach { (id, n) -> Stock(content.item(id), hero.count(id), n) } }
    Label("The main thing in it decides what it does", style = Type.smallStrong, colour = c.quiet)
    dish.choose.forEach { m -> Pick("${m.count} ${content.item(m.item).name.lowercase()}", m.item == picked, { picked = m.item }, Modifier.fillMaxWidth(), note = "You have ${hero.count(m.item)}. It becomes ${content.item(m.makes).name.lowercase()}") }
    val fine = controller.world.enough(hero, dish, main)
    Action("Put it on the fire", { controller.field.put(dish.id, main) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = fine, icon = Icon.POT, note = if (fine) null else "Something is still missing")
    Label("Fumi says: ${dish.tip}", style = Type.small, colour = c.quiet)
    if (dish.hard > hero.skill(Skill.COOKING)) Label("Difficult for you. It becomes easier from level ${dish.hard} on.", style = Type.small, colour = c.warning)
}

/** The heat as a bar with a band on it. The words below say the same. */
@Composable
private fun Heat(pot: Pot) {
    val c = LocalColours.current
    val fits = pot.heat in pot.low..pot.high
    Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.tiny)) {
        Row {
            Label("Heat ${pot.heat}", Modifier.weight(1f), Type.strong, if (fits) c.party else c.enemy)
            Label("It wants ${pot.low} to ${pot.high}", style = Type.small, colour = c.quiet)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(28.dp)) {
            val w = maxWidth
            Box(Modifier.fillMaxWidth().offset(y = 8.dp).height(12.dp).clip(Shapes.bar).background(c.line))
            Box(Modifier.offset(x = w * (pot.low / 100f), y = 5.dp).width(w * ((pot.high - pot.low) / 100f)).height(18.dp).clip(Shapes.bar).background(c.party).border(1.5.dp, c.text, Shapes.bar))
            Box(Modifier.offset(x = (w * (pot.heat / 100f) - 5.dp).coerceIn(0.dp, w - 10.dp)).width(10.dp).height(28.dp).clip(Shapes.bar).background(c.text).border(1.5.dp, c.background, Shapes.bar))
        }
    }
}

@Composable
private fun PotNow(hero: Hero, pot: Pot, controller: Controller) {
    val c = LocalColours.current
    val content = controller.world.content
    val kettle = hero.pot ?: return
    val item = content.item(kettle.makes)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 60.dp)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.heading)
            Label("Turn ${pot.turn + 1} of ${Cooking.TURNS}", style = Type.small, colour = c.quiet)
        }
    }
    pot.past.lastOrNull()?.let { off -> Told(if (off == 0) "Just right." else if (off < 0) "Too cold, by ${-off}." else "Too hot, by $off.") }
    Heat(pot)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalAlignment = Alignment.CenterVertically) {
        repeat(Cooking.TURNS) { i ->
            val past = pot.past.getOrNull(i)
            Box(Modifier.size(24.dp).clip(CircleShape).background(if (past == 0) c.party else c.background).border(1.5.dp, if (past == null) c.line else if (past == 0) c.party else c.enemy, CircleShape).semantics { contentDescription = "Turn ${i + 1}: " + (if (past == null) "to come" else if (past == 0) "right" else if (past < 0) "too cold" else "too hot") }, Alignment.Center) {
                if (past != null) IconMark(if (past == 0) Icon.CHECK else if (past < 0) Icon.OPEN else Icon.CLOSE, if (past == 0) c.onPrimary else c.enemy, size = 16.dp)
            }
        }
        Label("${pot.good} right so far", style = Type.small, colour = c.quiet)
    }
}

@Composable
private fun OnFire(pot: Pot, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    pot.now?.let { Mark(Icon.POT, "Now: ${it.text.lowercase()}. ${sign(it.change)}", colour = c.special, style = Type.strong) }
    pot.next?.let { Mark(Icon.AWAY, "After that: ${it.text.lowercase()}. ${sign(it.change)}") }
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
        listOf(Fire.LESS to "Less fire", Fire.SAME to "Leave it", Fire.MORE to "More fire").forEachIndexed { i, (fire, text) ->
            Action(text, { controller.field.fire(fire) }, Modifier.weight(1f).fillMaxHeight(), Emphasis.MAIN, tall = true, icon = when (fire) { Fire.LESS -> Icon.OPEN; Fire.SAME -> Icon.FIRE; Fire.MORE -> Icon.CLOSE }, note = if (fire == Fire.SAME) "0" else if (fire.change > 0) "+${fire.change}" else "\u2212${-fire.change}", key = if (keys) "${i + 1}" else null)
        }
    }
    Label("Your hand and the pot count together. You can leave, and the pot waits.", style = Type.small, colour = c.quiet)
}

private fun sign(change: Int) = if (change == 0) "The heat stays" else if (change > 0) "Heat +$change" else "Heat \u2212${-change}"

@Composable
private fun ColumnScope.Served(state: GameState, controller: Controller, keys: Boolean, onAgain: () -> Unit) {
    val hero = state.hero ?: return
    val c = LocalColours.current
    val content = controller.world.content
    val run = state.kitchen
    val item = content.item(run.made ?: return)
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally) {
        ItemPicture(item, size = 104.dp, count = run.count)
        Label(item.name, style = Type.title, align = TextAlign.Center)
        if (item.quality == Quality.MASTER) Mark(Icon.STAR, "Every turn was right", colour = c.special, style = Type.strong)
        else if (run.pot != null) Label("${run.pot.good} of ${Cooking.TURNS} turns were right.", colour = c.quiet)
    }
    Label(item.text, Modifier.fillMaxWidth(), align = TextAlign.Center)
    val lines = item.bonus.lines()
    if (lines.isNotEmpty()) Label(lines.joinToString(", ") { (name, n) -> "$name +$n" } + ".", Modifier.fillMaxWidth(), align = TextAlign.Center)
    run.news.filter { it !is io.github.abecedapo.tabiji.world.News.Got }.forEach { Happened(it.line(content)) }
    if (hero.meal == item.id) Mark(Icon.CHECK, "Eaten. It helps for an hour, or until the next fight.", colour = c.party)
    else if (hero.count(item.id) > 0) Action("Eat it now", { controller.eat(item.id) }, Modifier.fillMaxWidth())
    Action("Cook something else", { onAgain(); controller.field.openKitchen() }, Modifier.fillMaxWidth(), icon = Icon.AGAIN)
    Action("Done", { controller.open(Screen.WORLD) }, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
}

// ---- Mina's list

@Composable
fun OrdersScreen(state: GameState, controller: Controller) = Page("Mina's list", { controller.open(Screen.WORLD) }) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val world = controller.world
    val content = world.content
    val mina = content.beings.getValue("mina")
    val here = hero.place == mina.place
    Label("Three people want something, and they pay more than any stall. The list is new in ${60 - (state.now.millis / 60_000).mod(60L)} min.", colour = c.quiet)
    if (!here) Mark(Icon.WALK, "Bring it to Mina, ${content.place(mina.place).name.replaceFirstChar { it.lowercase() }}.", colour = c.special)
    world.orders(state.now).forEach { order ->
        val who = content.beings.getValue(order.by)
        val done = world.filled(hero, order, state.now)
        val have = world.stock(hero, order)
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                Portrait(who)
                Column(Modifier.weight(1f)) {
                    Label(who.name, style = Type.strong)
                    Label(order.text, style = Type.small)
                }
            }
            if (done) Mark(Icon.CHECK, "Delivered. ${who.name} is happy.", colour = c.party, style = Type.strong)
            else {
                Stock(content.item(order.item), have, order.count)
                Action("Deliver for ${world.pay(order)} coins", { controller.field.deliver(order.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = here && have >= order.count, icon = Icon.COIN)
            }
        }
    }
    Label("Poor pieces do not count. The plainest ones go first, so you keep the good ones.", style = Type.small, colour = c.quiet)
}
