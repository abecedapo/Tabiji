package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Scrolls
import io.github.abecedapo.tabiji.rules.Brew
import io.github.abecedapo.tabiji.rules.Brewing
import io.github.abecedapo.tabiji.rules.Hue
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Sight
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Kind
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Recipe
import io.github.abecedapo.tabiji.world.brews
import io.github.abecedapo.tabiji.world.enough

/*
 * The kettle. A scroll says in Japanese what to do when the brew changes, and the brew changes all the time.
 * There is no clock: whoever needs to read a line three times may do so.
 */

private const val PEOPLE = 1.42f

/** What one sees in the kettle, as a sentence. */
private val Sight.text: String get() = if (quiet) "The brew is ${hue.title}, and it is quiet" else "The brew is ${hue.title}, and it bubbles"

private val Ladle.icon: Icon get() = when (this) { Ladle.SALT -> Icon.PLUS; Ladle.STIR -> Icon.AGAIN; Ladle.WATER -> Icon.OPEN; Ladle.FIRE -> Icon.FIRE; Ladle.WAIT -> Icon.AWAY }

@Composable
fun KettleScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.kettle
    val world = controller.world
    val place = world.content.place(hero.place)
    val me = figureOf(hero)
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val recipe = chosen?.let(world.content.recipes::get)
    val brew = run.brew
    Outside(
        if (place.home) "Your kettle" else "Sui's kettle", { if (brew == null && run.made == null && recipe != null) chosen = null else controller.open(Screen.WORLD) }, "Level ${hero.skill(Skill.BREWING)}", place, state,
        actors = { view -> listOf(Actor("", place.stand, 412f, PEOPLE, lean = -16f, figure = me)) + if (place.kettle) emptyList() else listOf(Actor("kettle.big", minOf(place.stand + 210f, view.centre + view.visible / 2 - 90f), 414f, 1.2f, contact = 0.8f)) },
        side = if (brew == null || run.made != null) null else ({ InTheKettle(hero, brew, controller) }),
        foot = if (brew == null || run.made != null) null else ({ Deeds(controller, keys) }),
    ) {
        when {
            run.made != null -> Bottled(state, controller, keys) { chosen = null }
            brew != null -> Scroll(hero, brew, controller)
            recipe != null -> Herbs(hero, recipe, controller)
            else -> {
                Label("What do you brew?", style = Type.heading)
                Column {
                    world.brews().sortedBy { it.hard }.forEachIndexed { i, r ->
                        if (i > 0) Divide()
                        val item = world.content.item(r.makes)
                        Line({ ItemPicture(item, size = 48.dp, count = r.count) }, item.name, if (world.enough(hero, r, null)) "You have everything for it" else "Something is missing", null) { chosen = r.id }
                    }
                }
            }
        }
    }
}

@Composable
private fun Herbs(hero: Hero, recipe: Recipe, controller: Controller) {
    val c = LocalColours.current
    val content = controller.world.content
    val item = content.item(recipe.makes)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 72.dp, count = recipe.count)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.heading)
            Label(item.use, style = Type.small, colour = c.quiet)
        }
    }
    val lines = item.bonus.lines()
    if (lines.isNotEmpty()) Label(lines.joinToString(", ") { (name, n) -> "$name +$n" } + " in normal quality.", style = Type.small, colour = c.quiet)
    item.trait?.let { Mark(Icon.STAR, "${it.title}. ${it.text}", colour = c.special) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) { recipe.needs.forEach { (id, n) -> Stock(content.item(id), hero.count(id), n) } }
    val fine = controller.world.enough(hero, recipe, null)
    Action("Put it into the water", { controller.field.steep(recipe.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = fine, icon = Icon.POT, note = if (fine) null else "Something is still missing")
    Label("The scroll beside the kettle is a new one each time. The brew waits for you, so take your time and read.", style = Type.small, colour = c.quiet)
    if (recipe.hard > hero.skill(Skill.BREWING)) Label("It asks for level ${recipe.hard}. From four levels above that on, one mistake does no harm.", style = Type.small, colour = c.quiet)
}

/** The surface of the brew. The words beside it say the same, so nobody has to see the colour. */
@Composable
private fun Surface(sight: Sight) {
    val colour = Paint.of(sight.hue.title)
    Box(Modifier.size(84.dp).clip(CircleShape).background(Paint.stone).border(1.5.dp, Paint.ink, CircleShape), Alignment.Center) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(colour).border(1.5.dp, Paint.ink, CircleShape), Alignment.Center) {
            if (!sight.quiet) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(9.dp, 16.dp, 11.dp).forEach { Box(Modifier.size(it).clip(CircleShape).background(if (sight.hue == Hue.WHITE) Paint.stone else Paint.of("white")).border(1.5.dp, Paint.ink, CircleShape)) }
            }
        }
    }
}

@Composable
private fun InTheKettle(hero: Hero, brew: Brew, controller: Controller) {
    val c = LocalColours.current
    val cauldron = hero.brew ?: return
    val item = controller.world.content.item(controller.world.content.recipes.getValue(cauldron.recipe).makes)
    val turn = brew.acts.size
    brew.past.lastOrNull()?.let { good ->
        val before = brew.sights[turn - 1]
        val line = Scrolls.write(brew.lines.first { if (before.quiet) it.hue == null else it.hue == before.hue })
        Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small)) {
            IconMark(if (good) Icon.CHECK else Icon.AGAIN, if (good) c.party else c.warning)
            Column {
                Label(if (good) "Right." else if (before.quiet) "It was quiet, so this line came first:" else "It was ${before.hue.title}, so this line was meant:", style = Type.strong)
                if (!good) { Phrase(line.kana, Type.strong, c.text); Label(line.meaning, style = Type.small, colour = c.quiet) }
            }
        }
    }
    brew.now?.let { sight ->
        Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
            Surface(sight)
            Column(Modifier.weight(1f)) {
                Label(sight.text + ".", style = Type.heading)
                Label("${item.name}, look ${turn + 1} of ${Brewing.TURNS}", style = Type.small, colour = c.quiet)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalAlignment = Alignment.CenterVertically) {
        repeat(Brewing.TURNS) { i ->
            val past = brew.past.getOrNull(i)
            Box(Modifier.size(24.dp).clip(CircleShape).background(if (past == true) c.party else c.background).border(1.5.dp, if (past == null) c.line else if (past) c.party else c.enemy, CircleShape).semantics { contentDescription = "Look ${i + 1}: " + if (past == null) "to come" else if (past) "right" else "wrong" }, Alignment.Center) {
                if (past != null) IconMark(if (past) Icon.CHECK else Icon.FALLEN, if (past) c.onPrimary else c.enemy, size = 16.dp)
            }
        }
        Label("${brew.good} right", style = Type.small, colour = c.quiet)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scroll(hero: Hero, brew: Brew, controller: Controller) {
    val c = LocalColours.current
    val told = hero.brew?.told == true
    val sounds = LocalSounds.current
    Panel(special = true) {
        Label("The scroll says. Its first line goes before all others:", style = Type.small, colour = c.quiet)
        brew.lines.forEachIndexed { i, verse ->
            if (i > 0) Divide()
            val line = Scrolls.write(verse)
            Column(Modifier.semantics(mergeDescendants = true) { }) {
                Phrase(line.kana, Type.strong, if (i == 0) c.special else c.text)
                if (sounds(line.kana)) Label(Kana.romaji(line.kana), style = Type.small, colour = c.quiet)
                if (told) Label(line.meaning, style = Type.small)
            }
        }
        if (!told) Action("Have it read out", controller.field::readScroll, Modifier.fillMaxWidth(), icon = Icon.EYE, note = "Then it cannot become a master brew any more")
    }
    Label("Nothing hurries you. You can leave, and the kettle waits.", style = Type.small, colour = c.quiet)
}

/** What a hand can do. It stays in place while one reads. */
@Composable
private fun Deeds(controller: Controller, keys: Boolean) = Ladle.entries.withIndex().chunked(3).forEach { row ->
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
        row.forEach { (i, act) -> Action(act.title, { controller.field.ladle(act) }, Modifier.weight(1f).fillMaxHeight(), Emphasis.MAIN, icon = act.icon, key = if (keys) "${i + 1}" else null) }
    }
}

@Composable
private fun ColumnScope.Bottled(state: GameState, controller: Controller, keys: Boolean, onAgain: () -> Unit) {
    val hero = state.hero ?: return
    val c = LocalColours.current
    val content = controller.world.content
    val run = state.kettle
    val item = content.item(run.made ?: return)
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally) {
        ItemPicture(item, size = 104.dp, count = run.count)
        Label(item.name, style = Type.title, align = TextAlign.Center)
        if (item.quality == Quality.MASTER) Mark(Icon.STAR, "The scroll could not have wished for more", colour = c.special, style = Type.strong)
        else if (run.brew != null) Label("${run.brew.good} of ${Brewing.TURNS} looks were right.", colour = c.quiet)
    }
    Label(item.text, Modifier.fillMaxWidth(), align = TextAlign.Center)
    val lines = item.bonus.lines()
    if (lines.isNotEmpty()) Label(lines.joinToString(", ") { (name, n) -> "$name +$n" } + ".", Modifier.fillMaxWidth(), align = TextAlign.Center)
    item.awake?.let { Mark(Icon.STAR, "${it.title}. ${it.text}", colour = c.special) }
    run.news.filter { it !is News.Got }.forEach { Happened(it.line(content)) }
    if (hero.draught == item.id) Mark(Icon.CHECK, "Drunk. It helps for an hour, or until the next fight.", colour = c.party)
    else if (item.kind == Kind.DRAUGHT && hero.count(item.id) > 0) Action("Drink it now", { controller.drink(item.id) }, Modifier.fillMaxWidth())
    Action("Brew something else", { onAgain(); controller.field.openKettle() }, Modifier.fillMaxWidth(), icon = Icon.AGAIN)
    Action("Done", { controller.open(Screen.WORLD) }, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
}
