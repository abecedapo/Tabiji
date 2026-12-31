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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.Kind
import io.github.abecedapo.tabiji.world.Slot
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.given

private val Order = listOf(
    "Gear" to setOf(Kind.EQUIPMENT), "Food and remedies" to setOf(Kind.REMEDY, Kind.MEAL, Kind.DRAUGHT),
    "Fish and bait" to setOf(Kind.FISH, Kind.BAIT), "Material" to setOf(Kind.FIND), "Trade goods" to setOf(Kind.GOODS), "Keepsakes" to setOf(Kind.KEEPSAKE), "Tools" to setOf(Kind.TOOL), "For a task" to setOf(Kind.QUEST),
)

/** A grid of items of one kind, and next to it or below it everything about the chosen one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shelf(
    wide: Boolean, groups: List<Pair<String, List<Pair<Item, Int>>>>, chosen: String?, onChoose: (String?) -> Unit, empty: String,
    head: @Composable () -> Unit, note: @Composable (Item) -> String?, details: @Composable ColumnScope.(Item) -> Unit, modifier: Modifier = Modifier,
) {
    val c = LocalColours.current
    // One kind of thing at a time.
    val full = groups.filter { it.second.isNotEmpty() }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = full.firstOrNull { it.first == kind } ?: full.firstOrNull()
    val picked = groups.flatMap { it.second }.firstOrNull { it.first.id == chosen }?.first
    val grid: @Composable (Modifier) -> Unit = { m ->
        LazyVerticalGrid(GridCells.Adaptive(92.dp), m.padding(horizontal = Space.wide), horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            item("head", { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.wide)) {
                    head()
                    if (full.size > 1) FlowRow(Modifier.padding(bottom = Space.small), horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
                        full.forEach { (title, _) -> Pick(title, title == shown?.first, { kind = title; onChoose(null) }) }
                    }
                }
            }
            if (full.isEmpty()) item("empty", { GridItemSpan(maxLineSpan) }) { Label(empty, colour = c.quiet) }
            shown?.let { (title, list) ->
                items(list, { "${title}.${it.first.id}" }) { (item, count) ->
                    val on = item.id == chosen
                    Column(
                        Modifier.clip(Shapes.field).background(if (on) c.surface else Color.Transparent).border(1.5.dp, if (on) c.primary else Color.Transparent, Shapes.field)
                            .clickable(role = Role.Button) { onChoose(if (on) null else item.id) }.semantics { contentDescription = "${item.name}, $count" }.padding(Space.tiny),
                        Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
                    ) {
                        ItemPicture(item, size = 64.dp, count = count)
                        Label(item.name, style = Type.small, align = TextAlign.Center, maxLines = 2)
                        note(item)?.let { Label(it, style = Type.smallStrong, colour = c.quiet) }
                    }
                }
            }
            item("end", { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(Space.small)) }
        }
    }
    if (wide) Row(modifier) {
        grid(Modifier.weight(1.3f))
        Column(Modifier.weight(1f).widthIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(Space.wide), Arrangement.spacedBy(Space.normal)) {
            if (picked == null) Label("Choose something to see what it is good for.", colour = c.quiet) else details(picked)
        }
    } else Column(modifier) {
        grid(Modifier.weight(1f))
        if (picked != null) {
            Divide()
            Column(Modifier.background(c.background).heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(Space.wide), Arrangement.spacedBy(Space.normal)) { details(picked) }
        }
    }
}

private fun groups(hero: Hero, world: World, filter: (Item) -> Boolean = { true }) = Order.map { (title, kinds) ->
    title to hero.bag.mapNotNull { (id, count) -> world.content.find(id)?.let { it to count } }.filter { it.first.kind in kinds && filter(it.first) }.sortedByDescending { it.first.value }
}

@Composable
fun Purse(hero: Hero, world: World, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Space.wide), Alignment.CenterVertically) {
    Mark(Icon.COIN, "${hero.coins} coins", colour = LocalColours.current.text)
    Mark(Icon.BAG, "${World.SPACE - world.space(hero)} of ${World.SPACE} places")
}

@Composable
fun BagScreen(state: GameState, controller: Controller, wide: Boolean) {
    val hero = state.hero ?: return
    val world = controller.world
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Space.wide), verticalAlignment = Alignment.CenterVertically) { Label("Bag", style = Type.heading) }
        Shelf(wide, groups(hero, world), chosen, { chosen = it }, "Your bag is empty.", { Purse(hero, world) }, { null }, { BagDetails(it, state, controller) }, Modifier.weight(1f))
    }
}

/** Name, rarity and what it is good for. */
@Composable
private fun About(item: Item, short: Boolean = false) {
    val c = LocalColours.current
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 64.dp)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.heading)
            Label(listOfNotNull(item.rarity.title, item.slot?.title, if (item.twoHanded) "both hands" else null).joinToString(", "), style = Type.small, colour = rarityColour(item.rarity))
        }
    }
    if (short) return
    Label(item.text)
    Label(item.use, style = Type.small, colour = c.quiet)
    item.trait?.let { t ->
        if (item.awake != null) Mark(Icon.STAR, "${t.title}. ${t.text}", colour = c.special)
        else Mark(Icon.LOCK, "In fine quality and better: ${t.title}. ${t.text}")
    }
}

/** What changes when it is worn, in the numbers that a fight uses. */
@Composable
private fun Compare(before: Loadout, after: Loadout, perception: Int) {
    val c = LocalColours.current
    val rows = listOf(
        Triple("Attack", before.attack, after.attack), Triple("Defense", before.defense, after.defense), Triple("Health", before.health, after.health),
        Triple("Critical hits, %", before.critical, after.critical), Triple("Off balance, %", before.breaking, after.breaking), Triple("Remedy strength", before.healing, after.healing), Triple("Head start", before.focus, after.focus),
    ).filter { it.second != it.third } + (if (perception != 0) listOf(Triple("Perception", 0, perception)) else emptyList())
    if (rows.isEmpty()) return Label("Changes nothing for you right now.", style = Type.small, colour = c.quiet)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEach { (name, a, b) ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Label(name, Modifier.weight(1f), Type.small)
                Label(if (name == "Perception") (if (b > 0) "+$b" else "$b") else "$a to $b", style = Type.smallStrong, colour = if (b > a) c.party else c.enemy)
            }
        }
    }
}

@Composable
private fun BagDetails(item: Item, state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    val c = LocalColours.current
    val count = hero.count(item.id)
    var giving by remember(item.id) { mutableStateOf(false) }
    var dropping by remember(item.id) { mutableStateOf(false) }
    About(item, short = giving || dropping)
    if (!giving && !dropping && controller.world.can(hero, "museum") && item.id.substringBefore('_').let { it in controller.world.content.wanted && it !in controller.world.given(hero) }) Mark(Icon.CASE, "Missing in the museum", colour = c.special)
    if (item.kind == Kind.EQUIPMENT && !giving && !dropping) {
        val (before, after) = controller.world.compare(hero, item.id)
        val worn = item.slot?.let { hero.worn[it] }?.let { controller.world.content.item(it) }
        Compare(before, after, item.bonus.perception - (worn?.bonus?.perception ?: 0))
        if (item.slot == Slot.SHIELD && hero.worn[Slot.WEAPON]?.let { controller.world.content.item(it).twoHanded } == true) Label("Your weapon needs both hands. You would put it away.", style = Type.small, colour = c.warning)
    }
    when {
        giving -> Give(item, count, hero.friend?.name ?: "your friend", { n, note -> controller.give(item.id, n, note); giving = false }) { giving = false }
        dropping -> Confirm("Throw away one ${item.name}? You will not get it back.", "Throw away", { controller.discard(item.id); dropping = false }) { dropping = false }
        else -> Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
            when (item.kind) {
                Kind.EQUIPMENT -> Action("Put it on", { controller.wear(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN)
                Kind.MEAL -> Action(if (hero.meal == item.id) "Eaten, for an hour or until the next fight" else "Eat it now", { controller.eat(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = hero.meal != item.id)
                Kind.DRAUGHT -> Action(if (hero.draught == item.id) "Drunk, for an hour or until the next fight" else "Drink it now", { controller.drink(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = hero.draught != item.id, note = if (hero.draught != null && hero.draught != item.id) "It takes the place of the last one" else null)
                Kind.FISH -> if (item.parts.isNotEmpty()) Action(
                    "Clean one", { controller.field.clean(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN,
                    note = "Gives " + item.parts.entries.joinToString(" and ") { (id, n) -> "$n ${controller.world.content.item(id).name.lowercase()}" },
                )
                else -> Unit
            }
            if (item.tradable) Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                if (hero.friend != null) Action("Give to ${hero.friend?.name}", { giving = true }, Modifier.weight(1f), icon = Icon.GIFT)
                Action("Throw away", { dropping = true }, Modifier.weight(1f))
            } else Label("It belongs to a task, so it stays with you.", style = Type.small, colour = c.quiet)
        }
    }
}

@Composable
private fun Give(item: Item, max: Int, friend: String, onGive: (Int, String) -> Unit, onNo: () -> Unit) {
    var count by remember(item.id) { mutableIntStateOf(1) }
    var note by remember(item.id) { mutableStateOf("") }
    Panel(special = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Label("How many?", Modifier.weight(1f), Type.strong)
            if (max > 1) IconAction(Icon.MINUS, "One less", { if (count > 1) count-- })
            Label("$count", style = Type.heading)
            if (max > 1) IconAction(Icon.PLUS, "One more", { if (count < max) count++ })
        }
        Field(note, { note = it.take(World.NOTE) }, "A few words to go with it, if you like")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Action("Keep it", onNo, Modifier.weight(1f))
            Action("Give to $friend", { onGive(count, note) }, Modifier.weight(1f), Emphasis.MAIN, icon = Icon.GIFT)
        }
    }
}

// ---- The stall

@Composable
fun ShopScreen(state: GameState, controller: Controller, wide: Boolean) {
    val hero = state.hero ?: return
    val shop = state.shop ?: return
    val world = controller.world
    val owner = world.content.beings.getValue(shop)
    var selling by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopLine("${owner.name}'s stall", { controller.open(Screen.WORLD) })
        val head: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.normal)) {
                Purse(hero, world)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    Pick("Buy", !selling, { selling = false; chosen = null }, Modifier.weight(1f))
                    Pick("Sell", selling, { selling = true; chosen = null }, Modifier.weight(1f))
                }
            }
        }
        if (selling) Shelf(
            wide, groups(hero, world) { it.tradable }, chosen, { chosen = it }, "You have nothing that ${owner.name} could buy.", head, { "${world.sellPrice(hero, it.id, shop, now = state.now)} coins" },
            { item ->
                About(item)
                if (world.sellPrice(hero, item.id, shop, now = state.now) < world.sellPrice(hero, item.id, shop)) Label("${owner.name} has a lot of these today, so the price is lower.", style = Type.small, colour = LocalColours.current.quiet)
                Action("Sell one for ${world.sellPrice(hero, item.id, shop, now = state.now)} coins", { controller.sell(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.COIN)
            }, Modifier.weight(1f),
        ) else Shelf(
            wide, Order.map { (title, kinds) -> title to owner.sells.map { world.content.item(it) to 1 }.filter { it.first.kind in kinds } }, chosen, { chosen = it }, "Sold out.", head, { "${world.buyPrice(hero, it.id, shop)} coins" },
            { item ->
                val price = world.buyPrice(hero, item.id, shop)
                About(item)
                if (item.id in hero.worn.values) Label("You are wearing one.", style = Type.small, colour = LocalColours.current.quiet)
                else if (item.kind == Kind.EQUIPMENT) {
                    // Compared as if it were in the bag already.
                    val (before, after) = world.compare(hero.copy(bag = hero.bag + (item.id to 1)), item.id)
                    Compare(before, after, item.bonus.perception)
                }
                hero.count(item.id).let { if (it > 0) Label("You have $it.", style = Type.small, colour = LocalColours.current.quiet) }
                Action(if (hero.coins >= price) "Buy for $price coins" else "$price coins, you have ${hero.coins}", { controller.buy(item.id) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = hero.coins >= price, icon = Icon.COIN)
            }, Modifier.weight(1f),
        )
    }
}
