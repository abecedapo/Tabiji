package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.world.Bed
import io.github.abecedapo.tabiji.world.CHEST
import io.github.abecedapo.tabiji.world.Hall
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.Kind
import io.github.abecedapo.tabiji.world.Moment
import io.github.abecedapo.tabiji.world.Room
import io.github.abecedapo.tabiji.world.SHELF
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.beds
import io.github.abecedapo.tabiji.world.canAdd
import io.github.abecedapo.tabiji.world.canBathe
import io.github.abecedapo.tabiji.world.given
import io.github.abecedapo.tabiji.world.offers
import io.github.abecedapo.tabiji.world.plans
import io.github.abecedapo.tabiji.world.rooms

/** What can be looked at in the house. The garden and the alcove appear with their rooms. */
private enum class Corner(val title: String, val room: String?) { ROOMS("Rooms", null), GARDEN("Garden", "garden"), CHEST("Chest", null), ALCOVE("Alcove", "shelf") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HouseScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Plum house", { controller.open(Screen.WORLD) }, if (wide) 1000.dp else TextWidth, end = { state.hero?.let { Mark(Icon.COIN, "${it.coins}", colour = LocalColours.current.text) } }) {
    val hero = state.hero ?: return@Page
    val world = controller.world
    val have = world.rooms(hero)
    var chosen by rememberSaveable { mutableStateOf(if ("garden" in have && world.beds(hero).any { it?.ready(state.now) == true }) Corner.GARDEN else Corner.ROOMS) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Corner.entries.filter { it.room == null || it.room in have }.forEach { Pick(it.title, it == chosen, { chosen = it }) }
    }
    when (chosen) {
        Corner.ROOMS -> Rooms(state, hero, controller, wide)
        Corner.GARDEN -> Garden(state, hero, controller, wide)
        Corner.CHEST -> Chest(hero, controller, wide)
        Corner.ALCOVE -> Alcove(hero, controller)
    }
}

/** Puts [items] into one column on a phone and into two on a computer. */
@Composable
internal fun <T> Columns(items: List<T>, wide: Boolean, one: @Composable ColumnScope.(T) -> Unit) {
    if (!wide) Column(verticalArrangement = Arrangement.spacedBy(Space.normal)) { items.forEach { one(it) } }
    else Row(horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
        repeat(2) { side -> Column(Modifier.weight(1f), Arrangement.spacedBy(Space.normal)) { items.filterIndexed { i, _ -> i % 2 == side }.forEach { one(it) } } }
    }
}

private val RoomIcons = mapOf("garden" to Icon.SPROUT, "hearth" to Icon.POT, "bench" to Icon.HAMMER, "shelf" to Icon.PICTURE, "yard" to Icon.PAW, "study" to Icon.LEARN, "bath" to Icon.FIRE, "kettle" to Icon.POTION)

@Composable
private fun Rooms(state: GameState, hero: Hero, controller: Controller, wide: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    val have = world.rooms(hero)
    Label(if (hero.friend == null) "Every room is built once, and it stays." else "You and ${hero.friend!!.name} share this house. What one of you builds, both of you have.", style = Type.small, colour = c.quiet)
    if (hero.pot != null || hero.work != null) Label("What you left on the fire or on the bench waits for you.", style = Type.small, colour = c.quiet)
    Columns(world.plans(hero).sortedBy { it.id in have }, wide) { room -> RoomPanel(room, room.id in have, state, hero, controller) }
    world.content.rooms.values.filter { it !in world.plans(hero) }.forEach { Mark(Icon.LOCK, "${it.name}: needs the ${world.content.rooms.getValue(it.after!!).name.lowercase()} first") }
}

@Composable
private fun RoomPanel(room: Room, ready: Boolean, state: GameState, hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    val by = hero.marks.firstOrNull { it.step == "room.${room.id}" }?.by
    Panel(special = !ready && world.canAdd(hero, room)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
            IconMark(RoomIcons[room.id] ?: Icon.HOUSE, if (ready) c.party else c.text)
            Label(room.name, Modifier.weight(1f), Type.strong)
            if (ready) Mark(Icon.CHECK, if (by != null) "Built by $by" else "Ready", colour = c.party)
        }
        Label(room.text, style = Type.small, colour = c.quiet)
        Label(room.use, style = Type.smallStrong)
        if (ready) {
            if (room.id == "bath") world.canBathe(hero, state.now).let { can ->
                Action("Take a bath", controller.home::bathe, Modifier.fillMaxWidth(), enabled = can, icon = Icon.FIRE, note = if (can) null else "The water needs an hour to get hot again")
            }
            return@Panel
        }
        room.needs.forEach { (id, n) -> Stock(world.content.item(id), hero.count(id), n) }
        val can = world.canAdd(hero, room)
        Action("Build it for ${room.coins} coins", { controller.home.add(room.id) }, Modifier.fillMaxWidth(), if (can) Emphasis.MAIN else Emphasis.NORMAL, enabled = can, icon = Icon.HAMMER,
            note = if (can) null else if (hero.coins < room.coins) "You need ${room.coins - hero.coins} more coins" else "Some material is missing")
    }
}

// ---- The garden

private fun left(bed: Bed, now: Moment): String = ((bed.ripe - now.millis + 59_999) / 60_000).let { m -> if (m >= 60) "${(m + 59) / 60} h" else "$m min" }

@Composable
private fun Garden(state: GameState, hero: Hero, controller: Controller, wide: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    val beds = world.beds(hero)
    val ripe = beds.count { it?.ready(state.now) == true }
    var chosen by rememberSaveable { mutableStateOf(beds.indexOfFirst { it == null }) }
    val card: @Composable (Int, Modifier) -> Unit = { i, m -> BedCard(i, beds[i], state.now, hero, controller, i == chosen, m) { chosen = i } }
    if (wide) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.normal)) { beds.indices.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) } }
    else beds.indices.chunked(2).forEach { two -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.normal)) { two.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) } } }
    if (ripe > 0) Action(if (ripe == 1) "Harvest one bed" else "Harvest $ripe beds", controller.home::harvest, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.LEAF)
    val bed = chosen.takeIf { it in beds.indices && beds[it] == null }
    if (bed == null) return Label(if (beds.all { it != null }) "Every bed is taken. It grows in real hours, whether you play or not." else "Choose an empty bed.", style = Type.small, colour = c.quiet)
    val seeds = world.content.crops.values.filter { hero.count(it.item) > 0 }
    Label("What do you plant in bed ${bed + 1}? One piece is the seed.", style = Type.smallStrong)
    if (seeds.isEmpty()) Label("You have nothing that grows: ${world.content.crops.values.joinToString(", ") { world.content.item(it.item).name.lowercase() }}.", colour = c.quiet)
    Columns(seeds, wide) { crop ->
        val item = world.content.item(crop.item)
        Line({ ItemPicture(item, size = 48.dp, count = hero.count(item.id)) }, item.name, "${crop.gives} pieces after ${crop.hours} hours. ${crop.text}", "Plant") { controller.home.plant(bed, item.id); chosen = -1 }
    }
    if (hero.friend != null) Label("Both of you harvest your own share of everything that grows here.", style = Type.small, colour = c.quiet)
}

/** One bed: earth below, and what grows in it above. */
@Composable
private fun BedCard(index: Int, bed: Bed?, now: Moment, hero: Hero, controller: Controller, chosen: Boolean, modifier: Modifier, onChoose: () -> Unit) {
    val c = LocalColours.current
    val item = bed?.let { controller.world.content.item(it.crop.item) }
    val ready = bed?.ready(now) == true
    val state = when { bed == null -> "Empty"; ready -> "Ripe"; else -> "${left(bed, now)} left" }
    Column(
        modifier.clip(Shapes.button).background(c.surface).border(if (chosen) 2.5.dp else 1.5.dp, if (ready) c.special else if (chosen) c.primary else c.line, Shapes.button)
            .clickable(enabled = bed == null, role = Role.Button, onClick = onChoose).semantics(mergeDescendants = true) { contentDescription = "Bed ${index + 1}. ${item?.name ?: ""} $state" }.padding(Space.normal),
        Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally,
    ) {
        // The older it is, the larger it looks.
        val grown = if (bed == null) 0f else if (ready) 1f else 1f - ((bed.ripe - now.millis).toFloat() / (bed.crop.hours * 3_600_000L)).coerceIn(0f, 1f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp), Alignment.BottomCenter) { if (item != null) if (grown < 0.3f) IconMark(Icon.SPROUT, c.party, size = 32.dp) else Picture(item.art, null, Modifier.size((28 + 36 * grown).dp), item.variant) }
            Box(Modifier.width(92.dp).height(14.dp).clip(Shapes.bar).background(Paint.earth).border(1.5.dp, c.text, Shapes.bar))
        }
        Label(item?.name ?: "Bed ${index + 1}", style = Type.strong, align = TextAlign.Center)
        if (ready) Mark(Icon.CHECK, state, colour = c.special, style = Type.smallStrong) else Label(state, style = Type.small, colour = c.quiet)
        if (bed?.by != null) Label("From ${bed.by}", style = Type.small, colour = c.quiet)
    }
}

// ---- The chest and the alcove

/** Things in a flowing grid. A tap does something with one of them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Things(items: List<Pair<Item, Int>>, does: String, size: Dp = 60.dp, note: (Item) -> String? = { null }, onClick: (Item) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        items.forEach { (item, count) ->
            Column(
                Modifier.width(88.dp).clip(Shapes.field).clickable(role = Role.Button, onClickLabel = does) { onClick(item) }.semantics { contentDescription = "${item.name}, $count" }.padding(Space.tiny),
                Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
            ) {
                ItemPicture(item, size = size, count = count)
                Label(item.name, style = Type.small, align = TextAlign.Center, maxLines = 2)
                note(item)?.let { Label(it, style = Type.smallStrong, colour = LocalColours.current.quiet) }
            }
        }
    }

private fun World.sorted(things: Map<String, Int>): List<Pair<Item, Int>> = things.mapNotNull { (id, n) -> content.find(id)?.let { it to n } }.sortedWith(compareBy({ it.first.kind }, { it.first.name }))

@Composable
private fun Chest(hero: Hero, controller: Controller, wide: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    var all by rememberSaveable { mutableStateOf(true) }
    Label("Only you can open your chest. Tap a thing to move it.", style = Type.small, colour = c.quiet)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { Pick("Whole pile", all, { all = true }); Pick("One piece", !all, { all = false }) }
    Columns(listOf(true, false), wide) { chest ->
        val things = world.sorted(if (chest) hero.chest else hero.bag.filterKeys { world.content.find(it)?.kind != Kind.QUEST })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(if (chest) "In the chest" else "In your bag", Modifier.weight(1f), Type.strong)
            Label(if (chest) "${hero.chest.size} of $CHEST" else "${World.SPACE - world.space(hero)} of ${World.SPACE}", style = Type.small, colour = c.quiet)
        }
        if (things.isEmpty()) Label(if (chest) "The chest is empty." else "Your bag is empty.", colour = c.quiet)
        Things(things, if (chest) "Take it out" else "Put it in") { item ->
            if (chest) controller.home.fetch(item.id, if (all) hero.chest[item.id] ?: 0 else 1) else controller.home.stow(item.id, if (all) hero.count(item.id) else 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Alcove(hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    Label("Each keepsake in here gives you 2 health. Tap one to take it back.", style = Type.small, colour = c.quiet)
    FlowRow(Modifier.fillMaxWidth().clip(Shapes.button).background(c.field).border(1.5.dp, c.line, Shapes.button).padding(Space.normal), Arrangement.spacedBy(Space.normal, Alignment.CenterHorizontally), Arrangement.spacedBy(Space.normal)) {
        repeat(SHELF) { i ->
            val item = hero.shelf.getOrNull(i)?.let(world.content::find)
            Column(Modifier.width(92.dp).heightIn(min = 108.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(76.dp).clip(Shapes.field).background(if (item != null) c.surface else Color.Transparent).border(1.5.dp, c.line, Shapes.field)
                        .then(if (item != null) Modifier.clickable(role = Role.Button, onClickLabel = "Take it back") { controller.home.show(item.id) } else Modifier).padding(8.dp),
                    Alignment.Center,
                ) { if (item != null) Picture(item.art, item.name, Modifier.size(60.dp), item.variant) }
                Label(item?.name ?: "Free", style = Type.small, colour = if (item != null) c.text else c.quiet, align = TextAlign.Center, maxLines = 2)
            }
        }
    }
    val more = world.sorted(hero.bag.filterKeys { world.content.find(it)?.kind == Kind.KEEPSAKE })
    if (more.isNotEmpty()) Label("In your bag", style = Type.strong)
    else Label("You find keepsakes at festivals, in stories, and when a room of the museum is full.", colour = c.quiet)
    Things(more, "Show it", 64.dp) { controller.home.show(it.id) }
}

// ---- The museum

@Composable
fun MuseumScreen(state: GameState, controller: Controller) = Page("Paper house", { controller.open(Screen.WORLD) }, 760.dp) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val world = controller.world
    val there = world.given(hero)
    Label("${there.size} of ${world.content.wanted.size} things. " + if (hero.friend == null) "One of each is enough." else "You and ${hero.friend!!.name} collect together.", style = Type.small, colour = c.quiet)
    val offers = world.offers(hero)
    if (offers.isNotEmpty()) Panel(special = true) {
        Label(if (offers.size == 1) "You carry something that is missing here" else "You carry ${offers.size} things that are missing here", style = Type.strong)
        if (offers.size > 2) Action("Give all of them", { offers.forEach(controller.home::donate) }, Modifier.fillMaxWidth(), icon = Icon.CASE, note = "One plain piece of each")
        offers.forEachIndexed { i, id ->
            if (i > 0) Divide()
            val item = world.content.item(id)
            Line({ ItemPicture(item, size = 48.dp) }, item.name, if (item.quality?.let { it.ordinal > 1 } == true) "This is a good one. A plain one would do as well" else item.text, "Give") { controller.home.donate(id) }
        }
    }
    world.content.halls.forEach { HallPanel(it, there, hero, controller) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HallPanel(hall: Hall, there: Set<String>, hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val content = controller.world.content
    val have = hall.items.count { it in there }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("The room of ${hall.name.lowercase()}", Modifier.weight(1f), Type.strong)
            if (have == hall.items.size) Mark(Icon.CHECK, "Complete", colour = c.party) else Label("$have of ${hall.items.size}", style = Type.small, colour = c.quiet)
        }
        Bar(have, hall.items.size, c.party, Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            hall.items.forEach { id ->
                val item = content.item(id)
                val by = hero.marks.firstOrNull { it.step == "gave.$id" }?.by
                Column(Modifier.width(84.dp).semantics(mergeDescendants = true) { contentDescription = item.name + if (id in there) ", in the museum" else ", missing" }, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                    if (id in there) ItemPicture(item, size = 56.dp)
                    else Box(Modifier.size(56.dp).clip(Shapes.field).border(1.5.dp, c.line, Shapes.field), Alignment.Center) { IconMark(Icon.HELP, c.quiet, size = 20.dp) }
                    Label(item.name, style = Type.small, colour = if (id in there) c.text else c.quiet, align = TextAlign.Center, maxLines = 2)
                    if (by != null) Label(by, style = Type.small, colour = c.quiet)
                }
            }
        }
        if (have == hall.items.size) Label(hall.text, style = Type.small, colour = c.quiet)
        else Label("When it is full: " + (hall.gives.keys.map { content.item(it).name.lowercase() } + "${hall.coins} coins").joinToString(" and ") + if (hall.id == "year") ". It takes a whole year" else "", style = Type.small, colour = c.quiet)
    }
}
