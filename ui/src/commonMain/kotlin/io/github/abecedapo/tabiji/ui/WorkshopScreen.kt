package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Bench
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.Kind
import io.github.abecedapo.tabiji.world.Material
import io.github.abecedapo.tabiji.world.Recipe
import io.github.abecedapo.tabiji.world.Station
import io.github.abecedapo.tabiji.world.station
import io.github.abecedapo.tabiji.world.Work
import io.github.abecedapo.tabiji.world.amount
import io.github.abecedapo.tabiji.world.anglerTitle
import io.github.abecedapo.tabiji.world.boldness
import io.github.abecedapo.tabiji.world.enough
import io.github.abecedapo.tabiji.world.knows
import io.github.abecedapo.tabiji.world.outcome

// ---- The workbench and the forge

@Composable
fun WorkshopScreen(state: GameState, controller: Controller, wide: Boolean) {
    val hero = state.hero ?: return
    val content = controller.world.content
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val recipe = chosen?.let(content.recipes::get)
    val work = hero.work
    val station = controller.world.station(hero) ?: Station.BENCH
    val title = station.title
    val end: @Composable () -> Unit = { Label("Level ${hero.skill(Skill.CRAFTING)}", style = Type.small, colour = LocalColours.current.quiet) }
    if (work != null || state.bench.made != null) return Page(title, { controller.open(Screen.WORLD) }, end = end) {
        if (work != null) AtWork(hero, work, state, controller) else Finished(state, controller)
    }
    if (wide) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // There is room for the details, so something is always open.
        val shown = recipe ?: recipes(hero, controller).let { all -> all.firstOrNull { ready(hero, it, controller) } ?: all.first() }
        Column(Modifier.widthIn(max = 1080.dp).fillMaxSize().padding(horizontal = Space.section)) {
            TopLine(title, { controller.open(Screen.WORLD) }) { end() }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) {
                val column = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = Space.small)
                Column(column) { Recipes(hero, controller, shown.id) { chosen = it } }
                Column(column, Arrangement.spacedBy(Space.normal)) { Details(hero, shown, controller) }
            }
        }
    } else if (recipe != null) Page(title, { chosen = null }, end = end) { Details(hero, recipe, controller) }
    else Page(title, { controller.open(Screen.WORLD) }, end = end) { Column { Recipes(hero, controller, null) { chosen = it } } }
}

/** What can be made where the hero stands. */
private fun recipes(hero: Hero, controller: Controller) = controller.world.content.let { c -> c.recipes.values.filter { it.at == (controller.world.station(hero) ?: Station.BENCH) } }

private fun ready(hero: Hero, r: Recipe, controller: Controller) = controller.world.knows(hero, r) && r.choose.ifEmpty { listOf(null) }.any { controller.world.enough(hero, r, it) }

@Composable
private fun Recipes(hero: Hero, controller: Controller, chosen: String?, onChoose: (String) -> Unit) {
    val c = LocalColours.current
    val content = controller.world.content
    val (now, later) = recipes(hero, controller).partition { ready(hero, it, controller) }
    listOf("You have everything for" to now, "Something is still missing" to later).filter { it.second.isNotEmpty() }.forEach { (title, list) ->
        Label(title, Modifier.padding(top = Space.small), Type.smallStrong, c.quiet)
        list.forEachIndexed { i, r ->
            if (i > 0) Divide()
            val item = content.item(r.makes)
            Line({ ItemPicture(item, size = 48.dp, count = r.count) }, item.name, if (controller.world.knows(hero, r)) item.slot?.title ?: item.use else "It has no name yet", null, if (r.id == chosen) Modifier.clip(Shapes.field).background(c.surface) else Modifier) { onChoose(r.id) }
        }
    }
}

@Composable
private fun Details(hero: Hero, recipe: Recipe, controller: Controller) {
    val c = LocalColours.current
    val content = controller.world.content
    val item = content.item(recipe.makes)
    var picked by rememberSaveable(recipe.id) { mutableStateOf(recipe.choose.firstOrNull { controller.world.enough(hero, recipe, it) }?.item ?: recipe.choose.firstOrNull()?.item) }
    val material = recipe.choose.firstOrNull { it.item == picked }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 72.dp, count = recipe.count)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.heading)
            Label(item.slot?.title ?: item.use, style = Type.small, colour = c.quiet)
        }
    }
    Label(item.text)
    val lines = item.bonus.lines()
    if (lines.isNotEmpty()) Label(lines.joinToString(", ") { (name, n) -> "$name +$n" } + " in normal quality.", style = Type.small, colour = c.quiet)
    item.trait?.let { Mark(Icon.STAR, (if (item.wakes) "In fine quality and better: " else "") + "${it.title}. ${it.text}", colour = c.special) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) { recipe.needs.forEach { (id, n) -> Stock(content.item(id), hero.count(id), n) } }
    if (recipe.choose.isNotEmpty()) {
        Label("Choose the material", style = Type.smallStrong, colour = c.quiet)
        recipe.choose.forEach { m -> MaterialPick(m, content.item(m.item), hero.count(m.item), m.item == picked) { picked = m.item } }
    }
    val knows = controller.world.knows(hero, recipe)
    recipe.clue?.takeIf { !knows }?.let { Mark(Icon.TALK, it, colour = c.special, style = Type.strong) }
    val fine = knows && controller.world.enough(hero, recipe, material)
    Action("Begin", { controller.field.lay(recipe.id, material) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = fine, icon = Icon.HAMMER, note = if (fine) null else if (!knows) "It needs a name first" else "Something is still missing")
    if (recipe.hard > hero.skill(Skill.CRAFTING)) Label("Difficult for you. It becomes easier from level ${recipe.hard} on.", style = Type.small, colour = c.warning)
}

@Composable
private fun MaterialPick(m: Material, item: Item, have: Int, chosen: Boolean, onClick: () -> Unit) =
    Pick("${m.count} ${item.name.lowercase()}", chosen, onClick, Modifier.fillMaxWidth(), note = "You have $have. At best it becomes ${m.best.title.lowercase()}")

private fun name(quality: Quality, count: Int?) = if (count == null) quality.title else if (count == 1) "one piece" else "$count pieces"

/** Three stages, each with a steady or a bold hand. */
@Composable
private fun AtWork(hero: Hero, work: Work, state: GameState, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    val recipe = world.content.recipes.getValue(work.recipe)
    val item = world.content.item(recipe.makes)
    val gear = item.kind == Kind.EQUIPMENT || item.rod > 0
    val rest = Bench.STAGES - work.stage
    fun at(score: Int) = world.outcome(work, score).let { name(it, if (gear) null else amount(recipe.count, it)) }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 72.dp)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.heading)
            Label("Step ${work.stage + 1} of ${Bench.STAGES}: ${recipe.stages[work.stage].lowercase()}", style = Type.strong, colour = c.special)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        recipe.stages.forEachIndexed { i, stage ->
            val done = i < work.stage
            Column(
                Modifier.weight(1f).clip(Shapes.field).background(if (done) c.primary else c.surface).border(1.5.dp, if (i == work.stage) c.special else if (done) c.primary else c.line, Shapes.field).padding(Space.small)
                    .semantics(mergeDescendants = true) { contentDescription = stage + if (done) ", done" else if (i == work.stage) ", now" else "" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Label(stage, style = Type.smallStrong, colour = if (done) c.onPrimary else if (i == work.stage) c.special else c.quiet, align = TextAlign.Center, maxLines = 1) }
        }
    }
    if (work.stage > 0) Label(
        when (state.bench.good) { true -> "That could not have gone better."; false -> "A flaw. You smooth it as well as you can."; null -> "Clean work." },
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, colour = if (state.bench.good == false) c.warning else c.text,
    )
    Label("With steady hands to the end: ${at(work.score + rest).lowercase()}. At best it can be: ${at(work.score + 2 * rest).lowercase()}.", colour = c.quiet)
    Action("Steady hand", { controller.field.work(bold = false) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.GUARD, note = "It always works")
    Action("Bold hand", { controller.field.work(bold = true) }, Modifier.fillMaxWidth(), icon = Icon.HAMMER, note = "${world.boldness(hero)} % to do it twice as well, otherwise it leaves a flaw")
    Label("You can stop here and go on later. The work stays here.", style = Type.small, colour = c.quiet)
}

@Composable
private fun Finished(state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    val c = LocalColours.current
    val content = controller.world.content
    val item = content.item(state.bench.made ?: return)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally) {
        ItemPicture(item, size = 120.dp, count = state.bench.count)
        Label(item.name, style = Type.title, align = TextAlign.Center)
        if (item.quality == Quality.MASTER) Mark(Icon.STAR, "A masterpiece", colour = c.special, style = Type.strong)
    }
    val lines = item.bonus.lines()
    if (lines.isNotEmpty()) Label(lines.joinToString(", ") { (name, n) -> "$name +$n" } + ".", align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    item.awake?.let { Mark(Icon.STAR, "${it.title}. ${it.text}", colour = c.special) }
    state.bench.news.filter { it !is io.github.abecedapo.tabiji.world.News.Got }.forEach { Happened(it.line(content)) }
    if (item.slot != null && hero.count(item.id) > 0 && item.id !in hero.worn.values) Action("Put it on", { controller.wear(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    else if (item.id in hero.worn.values) Mark(Icon.CHECK, "You are wearing it", colour = c.party, style = Type.strong)
    Action(when (controller.world.station(hero)) { Station.FORGE -> "Back to the forge"; Station.ANVIL -> "Back to the anvil"; else -> "Back to the bench" }, controller.field::openBench, Modifier.fillMaxWidth(), if (item.slot == null || item.id in hero.worn.values) Emphasis.MAIN else Emphasis.NORMAL)
}

// ---- The book of fish, animals and enemies

@Composable
fun BookScreen(state: GameState, controller: Controller) = Page("Book of creatures", controller::back) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val content = controller.world.content
    var page by rememberSaveable { mutableStateOf(if (state.before == Screen.TRACKING || hero.catches.isEmpty() && hero.beasts.isNotEmpty()) 1 else if (hero.catches.isEmpty() && hero.foes.isNotEmpty()) 2 else 0) }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        listOf(Triple("Fish", hero.catches.size, content.fish.size), Triple("Animals", hero.beasts.size, content.quarries.size), Triple("Enemies", hero.foes.keys.count(content.enemies::containsKey), content.enemies.size)).forEachIndexed { i, (name, have, all) ->
            Pick(name, page == i, { page = i }, Modifier.weight(1f), note = "$have of $all")
        }
    }
    if (page == 1) content.quarries.values.forEach { q ->
        val known = hero.beasts[q.id]
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                if (known == null) Unknown() else Picture(q.art, null, Modifier.size(64.dp).clip(Shapes.field).background(c.field).border(1.5.dp, c.line, Shapes.field).padding(6.dp))
                Column(Modifier.weight(1f)) {
                    Label(if (known == null) "Not seen yet" else q.name, style = Type.strong)
                    Label(
                        if (known == null) q.clue + if (q.skill > hero.skill(Skill.TRACKING)) " From tracking level ${q.skill} on." else ""
                        else "Seen from close by ${if (known.seen == 1) "once" else "${known.seen} times"}" + if (known.clean > 0) ", ${known.clean} clean ${if (known.clean == 1) "shot" else "shots"}" else "",
                        style = Type.small, colour = c.quiet,
                    )
                }
                if (known != null) WordChip(content.words.getValue(q.word))
            }
            if (known != null) {
                Label(q.about, style = Type.small)
                Label("It leaves: " + q.gives.entries.joinToString(", ") { (id, n) -> "$n ${content.item(id).name.lowercase()}" } + ".", style = Type.small, colour = c.quiet)
            }
        }
    } else if (page == 0) {
        controller.world.anglerTitle(hero)?.let { Mark(Icon.STAR, "People call you: $it", colour = c.special, style = Type.strong) }
        content.fish.values.forEach { f ->
            val known = hero.catches[f.id]
            val item = content.item(f.id)
            Panel {
                if (known != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                        ItemPicture(item, size = 64.dp)
                        Column(Modifier.weight(1f)) {
                            Label(item.name, style = Type.strong)
                            Label("${known.count} caught, longest ${known.best} cm", style = Type.small, colour = c.quiet)
                        }
                        WordChip(content.words.getValue(f.word))
                    }
                    Label(f.about, style = Type.small)
                    Label(item.use, style = Type.small, colour = c.quiet)
                } else Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                    Unknown()
                    Column(Modifier.weight(1f)) {
                        Label(f.clue, style = Type.small)
                        if (f.skill > hero.skill(Skill.FISHING)) Label("From fishing level ${f.skill} on.", style = Type.small, colour = c.quiet)
                    }
                }
            }
        }
    } else content.enemies.values.forEach { foe ->
        // Whoever has no place of their own lives in one of the ways below.
        val place = content.foes[foe.id]?.first
        val cave = content.caves.firstOrNull { d -> foe.id in d.foes.map { it.id } }
        val wins = hero.foes[foe.id]
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                if (wins == null) Unknown() else Picture(foe.art, null, Modifier.size(64.dp).clip(Shapes.field).background(c.field).border(1.5.dp, c.line, Shapes.field).padding(6.dp), foe.variant)
                Column(Modifier.weight(1f)) {
                    Label(if (wins == null) "Not met yet" else foe.name, style = Type.strong)
                    Label(
                        if (wins == null) (if (cave != null) "Down below: ${cave.name.replaceFirstChar { it.lowercase() }}." else if (place?.chart == "river") "Gen, Umi and the notice board know more." else "It lives in this region: ${place?.region}.") else "${place?.name ?: cave?.name}. " + when (wins) { 0 -> "Not beaten yet"; 1 -> "Beaten once"; else -> "Beaten $wins times" },
                        style = Type.small, colour = c.quiet,
                    )
                }
                if (wins != null) WordChip(content.words.getValue(foe.word))
            }
            if (wins == null) return@Panel
            Label(foe.story, style = Type.small)
            if (wins >= 1 && foe.loot.isNotEmpty()) Label("It leaves: ${content.item(foe.loot).name.lowercase()}.", style = Type.small, colour = c.quiet)
            // Every enemy gives itself away a little more each time.
            foe.notes.forEachIndexed { i, note ->
                val need = if (i == 0) 1 else 3
                if (wins >= need) Mark(Icon.EYE, note, colour = c.text) else Mark(Icon.LOCK, if (need == 1) "Win once to learn how it fights" else "Win ${need - wins} more ${if (need - wins == 1) "time" else "times"} to find its weakness")
            }
        }
    }
}

@Composable
private fun Unknown() {
    val c = LocalColours.current
    Box(Modifier.size(64.dp).clip(Shapes.field).border(1.5.dp, c.line, Shapes.field), Alignment.Center) { IconMark(Icon.HELP, c.quiet, description = "Unknown") }
}
