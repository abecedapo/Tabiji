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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.CircleDesk
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.PartyRun
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.awake
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.session.Audience
import io.github.abecedapo.tabiji.session.Call
import io.github.abecedapo.tabiji.session.Complaint
import io.github.abecedapo.tabiji.session.DuelRounds
import io.github.abecedapo.tabiji.session.Message
import io.github.abecedapo.tabiji.session.Person
import io.github.abecedapo.tabiji.session.Relation
import io.github.abecedapo.tabiji.world.COINS
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.MOST_TRADED
import io.github.abecedapo.tabiji.world.Mate
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState
import io.github.abecedapo.tabiji.world.appearance
import io.github.abecedapo.tabiji.world.measures
import io.github.abecedapo.tabiji.world.spare

/** How the player ID is written, so that it can be read aloud. */
private fun String.spelled(): String = chunked(4).joinToString("-")

internal fun ago(seconds: Int): String = when {
    seconds < 90 -> "a minute ago"
    seconds < 3600 -> "${seconds / 60} minutes ago"
    seconds < 7200 -> "an hour ago"
    seconds < 86_400 -> "${seconds / 3600} hours ago"
    seconds < 172_800 -> "yesterday"
    else -> "${seconds / 86_400} days ago"
}

/** What a friend calls for, in the middle of a sentence. */
fun gatheringName(foe: String, content: Content): String = when {
    foe == DuelRounds.ID -> "a duel"
    foe.substringBefore('.') in Delve.ROUTES -> content.cave(foe).let { "${it.name.replaceFirstChar { l -> l.lowercase() }}, ${runName(foe, content).replaceFirstChar { l -> l.lowercase() }}" }
    else -> content.foes[foe]?.second?.called ?: "a fight"
}

private fun amount(item: String, count: Int, content: Content): String = if (item == COINS) (if (count == 1) "1 coin" else "$count coins") else "$count ${content.find(item)?.name?.lowercase() ?: "things from a newer game"}"

// ---- Everybody

/** Two columns on a computer, one below the other on a phone. */
@Composable
internal fun Sides(wide: Boolean, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.normal), content = left)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.normal), content = right)
    } else { Column(verticalArrangement = Arrangement.spacedBy(Space.normal), content = left); Column(verticalArrangement = Arrangement.spacedBy(Space.normal), content = right) }
}

@Composable
fun FriendsScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Friends", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val view = state.circle
    if (!state.online) {
        Label("This build has no server, so nobody can join you. The whole journey works alone.")
        return@Page
    }
    if (!view.connected) Mark(Icon.AWAY, if (view.circle == null) "Looking for your friends. This needs a connection." else "No connection right now. This is how it was a moment ago.", colour = c.warning)
    Problem(state)
    Sides(
        wide,
        left = {
            view.circle?.calls.orEmpty().forEach { CallPanel(it, state, controller) }
            view.asked.forEach { AskPanel(it, state, controller) }
            view.offers.forEach { OfferPanel(it, state, hero, controller) }
            val gifts = controller.world.waiting(hero, state.friend.gifts)
            gifts.forEach { Wrapped(it, view.circle?.givers?.get(it.id), controller) }
            if (state.circle.party != null) Action("Back to your party", { controller.open(Screen.PARTY) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.TWO)
            Column {
                Entry(hero.friend?.let { "You travel with ${it.name}" } ?: "Travel together", Icon.WALK, { controller.open(Screen.FRIEND) }, note = if (hero.friend == null) "With one friend you can share a house and the story" else "You share a house and the story")
                Divide()
                Entry("Find somebody", Icon.SEARCH, { controller.open(Screen.PEOPLE) }, note = "With their name or their ID")
                Divide()
                Entry("Your page", Icon.HERO, { controller.open(Screen.ME) }, note = "What others see of you, and who")
            }
        },
        right = {
            val friends = view.friends.sortedWith(compareByDescending<Person> { it.unread > 0 }.thenByDescending { it.awake }.thenBy { it.idle ?: Int.MAX_VALUE }.thenBy { it.name })
            if (friends.isEmpty()) {
                if (view.circle != null) Label("Nobody is here yet, and nothing in this game waits for them. With friends you can fight side by side, spar, trade, write, and see each other in the contests.", colour = c.quiet)
            } else {
                Heading(if (friends.size == 1) "One friend" else "${friends.size} friends")
                Column { friends.forEachIndexed { i, f -> if (i > 0) Divide(); FriendLine(f, controller.world.content) { controller.circle.show(f) } } }
            }
            val sent = view.circle?.asks.orEmpty().filter { it.relation == Relation.ASKED }
            if (sent.isNotEmpty()) {
                Heading("You have asked")
                sent.forEach { p -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) { Label(p.name + (p.handle?.let { " @$it" } ?: ""), Modifier.weight(1f)); Action("Take back", { controller.circle.end(p) }, enabled = !state.busy) } }
            }
        },
    )
}

/** The face of somebody, or a plain one if they keep it to themselves. */
@Composable
private fun Face(person: Person, size: Dp = 48.dp) {
    val c = LocalColours.current
    val card = person.card
    if (card != null) Portrait(card.appearance, size = size)
    else Box(Modifier.size(size).clip(CircleShape).background(c.field).border(1.5.dp, c.line, CircleShape), Alignment.Center) { IconMark(Icon.HERO, c.quiet) }
}

private fun standing(person: Person, content: Content): String = when {
    person.awake -> "Playing now" + (person.card?.place?.let(content.places::get)?.let { ", ${it.name}" } ?: "")
    person.idle != null -> "Last seen ${ago(person.idle!!)}"
    person.card != null -> "Level ${person.card!!.level}"
    else -> person.handle?.let { "@$it" } ?: "Keeps to themselves"
}

@Composable
private fun FriendLine(person: Person, content: Content, onClick: () -> Unit) {
    val c = LocalColours.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(Shapes.field).clickable(role = Role.Button, onClickLabel = "Look", onClick = onClick), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
    ) {
        Face(person)
        Column(Modifier.weight(1f)) {
            Label(person.name, style = Type.strong)
            if (person.awake) Mark(Icon.CHECK, standing(person, content), colour = c.party) else Label(standing(person, content), style = Type.small, colour = c.quiet)
        }
        if (person.unread > 0) Label("${person.unread} new", Modifier.clip(Shapes.bar).background(c.special).padding(horizontal = Space.small, vertical = 2.dp), Type.smallStrong, c.background)
        IconMark(Icon.NEXT, c.quiet, size = 20.dp)
    }
}

@Composable
private fun CallPanel(call: Call, state: GameState, controller: Controller) = Panel(special = true) {
    val content = controller.world.content
    val duel = call.foe == DuelRounds.ID
    val friend = state.circle.friend(call.host)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        if (friend != null) Face(friend)
        Column(Modifier.weight(1f)) {
            Label(if (duel) "${call.name} would like to have a duel with you" else "${call.name} calls you together", style = Type.strong)
            val what = gatheringName(call.foe, content).let { if (call.foe in content.foes) "Against $it" else it.replaceFirstChar { l -> l.uppercase() } }
            Label(if (duel) "With wooden swords, and nothing to lose" else "$what. ${call.members} of ${call.size} are there", style = Type.small, colour = LocalColours.current.quiet)
        }
    }
    Action(if (state.busy) "Connecting" else if (duel) "Take a sword" else "Come along", { controller.joinCall(call) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy, icon = if (duel) Icon.ATTACK else Icon.TWO)
}

@Composable
private fun AskPanel(person: Person, state: GameState, controller: Controller) = Panel(special = true) {
    val c = LocalColours.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Face(person)
        Column(Modifier.weight(1f)) {
            Label(person.name, style = Type.strong)
            Label((person.handle?.let { "@$it " } ?: "") + "would like to be your friend", style = Type.small, colour = c.quiet)
            if (person.note.isNotBlank()) Label("\u201C${person.note}\u201D", style = Type.small)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Action("Not now", { controller.circle.reply(person, false) }, Modifier.weight(1f), enabled = !state.busy)
        Action("Yes", { controller.circle.reply(person, true) }, Modifier.weight(1f), Emphasis.MAIN, enabled = !state.busy, icon = Icon.CHECK)
    }
    Action("Block", { controller.circle.block(person.id, true) }, Modifier.fillMaxWidth(), enabled = !state.busy, note = "They cannot find you or ask again, and are not told")
}

@Composable
private fun OfferPanel(trade: Trade, state: GameState, hero: Hero, controller: Controller) = Panel(special = true) {
    val content = controller.world.content
    val have = controller.world.spare(hero, trade.wants)
    Mark(Icon.TRADE, "${trade.name} would like to trade", colour = LocalColours.current.text, style = Type.strong)
    TradeSides("You get", trade.item to trade.count, "You give", trade.wants to trade.wanted, content)
    if (have < trade.wanted) Label("You have ${if (have == 0) "none" else "only $have"} of that.", style = Type.small, colour = LocalColours.current.warning)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Action("No, thank you", { controller.circle.decline(trade) }, Modifier.weight(1f), enabled = !state.busy)
        Action("Agree", { controller.circle.agree(trade) }, Modifier.weight(1f), Emphasis.MAIN, enabled = have >= trade.wanted && content.find(trade.item).let { it != null || trade.item == COINS } && !state.busy)
    }
}

/** What changes hands, side by side. */
@Composable
private fun TradeSides(one: String, first: Pair<String, Int>, two: String, second: Pair<String, Int>, content: Content) = Row(horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
    listOf(one to first, two to second).forEach { (title, what) ->
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
            Label(title, style = Type.small, colour = LocalColours.current.quiet)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Thing(what.first, content, 44.dp)
                Label(amount(what.first, what.second, content), Modifier.weight(1f), Type.smallStrong)
            }
        }
    }
}

/** An item, or a heap of coins. */
@Composable
private fun Thing(item: String, content: Content, size: Dp) {
    val c = LocalColours.current
    content.find(item)?.let { return ItemPicture(it, size = size) }
    Box(Modifier.size(size).clip(Shapes.field).background(c.field).border(1.5.dp, c.line, Shapes.field), Alignment.Center) { IconMark(if (item == COINS) Icon.COIN else Icon.HELP, c.text) }
}

// ---- Finding somebody

@Composable
fun PeopleScreen(state: GameState, controller: Controller, platform: Platform) = Page("Find somebody", controller::back) {
    val c = LocalColours.current
    val me = state.circle.me
    var text by rememberSaveable { mutableStateOf("") }
    if (me.tag.isNotEmpty()) Panel {
        Label("Your ID", Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center)
        Label(me.tag.spelled(), Modifier.fillMaxWidth(), Type.title, align = TextAlign.Center)
        Label(me.handle?.let { "Friends find you with this ID, or as @$it." } ?: "Friends find you with this ID. You can also choose a user name on your own page.", Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center)
        Action(platform.shareLabel, { platform.share(me.tag.spelled(), Invitation.ID) }, Modifier.fillMaxWidth())
    } else Mark(Icon.AWAY, "Your ID appears as soon as there is a connection.", colour = c.warning)
    Field(text, { text = it.take(24) }, "Their ID, or the beginning of their user name", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search)) { controller.circle.find(text) }
    Action(if (state.busy) "Looking" else "Look for them", { controller.circle.find(text) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = text.trim().removePrefix("@").length >= 3 && !state.busy, icon = Icon.SEARCH)
    Problem(state)
    state.circle.found?.let { found ->
        if (found.isEmpty()) Label("Nobody with this name or ID can be found. Names are only shown to people whose owner allows it, an ID always works.", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, colour = c.quiet)
        Column { found.forEachIndexed { i, p ->
            if (i > 0) Divide()
            Line({ Face(p) }, p.name, (p.handle?.let { "@$it" } ?: "Found by ID") + when (p.relation) { Relation.FRIEND -> ", your friend"; Relation.ASKED -> ", you have asked"; Relation.ASKS -> ", would like to be your friend"; Relation.NONE -> "" }, "Look") { controller.circle.show(p) }
        } }
    }
}

// ---- One person

/** The numbers that two friends can compare, with their names. */
private val Compared = listOf(
    "level" to "Level", "quests" to "Quests finished", "places" to "Places found", "lessons" to "Lessons", "words" to "Words from the world", "fish" to "Kinds of fish", "beasts" to "Animals watched", "wins" to "Fights won", "depth" to "Deepest way",
    "pets" to "Animals at home", "rooms" to "Rooms", "museum" to "Things in the museum", "ribbons" to "Contest ribbons", "duels" to "Rivals beaten",
)

@Composable
fun PersonScreen(state: GameState, controller: Controller, wide: Boolean) = Page(state.circle.open?.name.orEmpty(), controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val person = state.circle.open ?: return@Page
    val c = LocalColours.current
    val content = controller.world.content
    val friend = person.relation == Relation.FRIEND
    Problem(state)
    Sides(
        wide,
        left = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
                val frame = Modifier.size(150.dp, 160.dp).clip(Shapes.button).background(c.field).padding(Space.small)
                val art = LocalArt.current
                val card = person.card
                if (card != null) FigurePicture(remember(art, card.appearance) { art.figure(card.appearance, content) }, "What ${person.name} looks like now", frame)
                else Box(frame, Alignment.Center) { IconMark(Icon.LOCK, c.quiet) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
                    Label(person.name, style = Type.heading)
                    person.handle?.let { Label("@$it", colour = c.quiet) }
                    if (card != null) Label("Level ${card.level}", style = Type.strong)
                    if (person.companion) Mark(Icon.HOUSE, "You travel together", colour = c.special)
                    if (person.idle != null) { if (person.awake) Mark(Icon.CHECK, standing(person, content), colour = c.party) else Mark(Icon.AWAY, standing(person, content)) }
                    if (card == null) Label(if (friend) "This page is private." else "Only friends see more.", style = Type.small, colour = c.quiet)
                }
            }
            if (person.about.isNotBlank()) Label("\u201C${person.about}\u201D")
            if (friend) Together(person, state, hero, controller) else Apart(person, state, controller)
        },
        right = {
            state.hero.deals.filter { it.with == person.id }.forEach { d ->
                Panel {
                    Mark(Icon.TRADE, if (d.sent) "Waiting for ${person.name}" else "On its way", colour = c.text, style = Type.strong)
                    TradeSides("On the table", d.down, "You would get", d.back, content)
                    if (d.mine && d.sent) Action("Take it back", { controller.circle.withdraw(d.id) }, Modifier.fillMaxWidth(), enabled = !state.busy)
                }
            }
            state.circle.offers.filter { it.with == person.id }.forEach { OfferPanel(it, state, hero, controller) }
            person.sheet?.let { sheet ->
                val mine = controller.world.measures(hero)
                Heading("You and ${person.name}")
                Panel { Compared.filter { it.first in sheet.numbers && ((sheet.numbers[it.first] ?: 0) > 0 || (mine[it.first] ?: 0) > 0) }.forEach { (id, name) -> Beside(name, mine[id] ?: 0, sheet.numbers.getValue(id)) } }
                val feats = content.feats.filter { (sheet.feats[it.id] ?: 0) > 0 }
                if (feats.isNotEmpty()) {
                    Heading("Milestones")
                    feats.sortedByDescending { sheet.feats[it.id] }.take(6).forEach { f -> FeatLine(f.name, "${sheet.feats[f.id]} of ${f.goals.size}", sheet.feats.getValue(f.id)) }
                    if (feats.size > 6) Label("And ${feats.size - 6} more.", style = Type.small, colour = c.quiet)
                }
            }
            if (friend) Farewell(person, state, controller)
        },
    )
}

/** Two numbers beside each other. The larger one is marked by more than its colour. */
@Composable
private fun Beside(name: String, mine: Int, theirs: Int) = Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
    val c = LocalColours.current
    Label("$mine", Modifier.widthIn(min = 44.dp), if (mine > theirs) Type.strong else Type.body, if (mine > theirs) c.party else c.text)
    Label(name, Modifier.weight(1f), Type.small, c.quiet, TextAlign.Center)
    Label("$theirs", Modifier.widthIn(min = 44.dp), if (theirs > mine) Type.strong else Type.body, if (theirs > mine) c.party else c.text, TextAlign.End)
}

@Composable
private fun Together(person: Person, state: GameState, hero: Hero, controller: Controller) {
    Action(if (person.unread > 0) "Read ${if (person.unread == 1) "the message" else "${person.unread} messages"}" else "Write", { controller.circle.chat(person) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.TALK)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Action("Trade or give", { controller.open(Screen.TRADE) }, Modifier.weight(1f), icon = Icon.TRADE)
        Action(if (state.busy) "Connecting" else "Duel", { controller.duel(person) }, Modifier.weight(1f), icon = Icon.ATTACK, enabled = !state.busy)
    }
    if (person.sheet != null) Action("Visit their house", { controller.open(Screen.VISIT) }, Modifier.fillMaxWidth(), icon = Icon.HOUSE)
    if (!person.awake && person.idle != null) Label("A duel begins once ${person.name} is there. A message can wait.", style = Type.small, colour = LocalColours.current.quiet)
    val open = controller.gatherings(hero)
    if (open.isNotEmpty()) Action("Call for a fight where you are", { controller.circle.prepare(open.first(), person) }, Modifier.fillMaxWidth(), icon = Icon.TWO, note = "Up to four of you")
}

@Composable
private fun Apart(person: Person, state: GameState, controller: Controller) {
    val c = LocalColours.current
    var note by rememberSaveable(person.id) { mutableStateOf("") }
    when (person.relation) {
        Relation.ASKED -> { Mark(Icon.CHECK, "You have asked. ${person.name} decides.", colour = c.party); Action("Take it back", { controller.circle.end(person) }, Modifier.fillMaxWidth(), enabled = !state.busy) }
        Relation.ASKS -> Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Action("Not now", { controller.circle.reply(person, false) }, Modifier.weight(1f), enabled = !state.busy)
            Action("Be friends", { controller.circle.reply(person, true) }, Modifier.weight(1f), Emphasis.MAIN, enabled = !state.busy)
        }
        else -> {
            Field(note, { note = it.take(CircleDesk.NOTE) }, "A few words, so that they know who you are")
            Action("Ask to be friends", { controller.circle.askFor(person, note) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy, icon = Icon.TWO)
        }
    }
    Trouble(person, null, state, controller)
}

/** Leaving somebody, blocking them, or telling whoever runs the server. */
@Composable
private fun Farewell(person: Person, state: GameState, controller: Controller) {
    var asking by remember(person.id) { mutableStateOf(false) }
    Column(Modifier.padding(top = Space.section), Arrangement.spacedBy(Space.small)) {
        if (asking) Panel(special = true) {
            Label("End the friendship with ${person.name}?" + (if (person.companion) " You also stop travelling together." else "") + " What lies on the table between you comes back.")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action("Stay friends", { asking = false }, Modifier.weight(1f))
                Action("End it", { controller.circle.end(person); asking = false }, Modifier.weight(1f), Emphasis.MAIN, enabled = !state.busy)
            }
        } else Action("End the friendship", { asking = true }, Modifier.fillMaxWidth())
        Trouble(person, null, state, controller)
    }
}

private val Complaint.title: String get() = when (this) { Complaint.INSULT -> "Insults or threats"; Complaint.UNWANTED -> "Unwanted messages"; Complaint.NAME -> "A bad name or text"; Complaint.OTHER -> "Something else" }

/** Blocking and reporting. Both work without any explanation to the other side. */
@Composable
private fun Trouble(person: Person, message: Message?, state: GameState, controller: Controller, onDone: () -> Unit = {}) {
    var open by remember(person.id, message?.id) { mutableStateOf(message != null) }
    var reason by remember(person.id) { mutableStateOf<Complaint?>(null) }
    if (!open) return Action("Block or report", { open = true }, Modifier.fillMaxWidth())
    Panel(special = true) {
        if (message != null) Label("\u201C${message.text}\u201D", style = Type.small)
        Label("Whoever is blocked cannot find you, write to you or see your page. They are not told.", style = Type.small)
        Action("Block ${person.name}", { controller.circle.block(person.id, true); onDone() }, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Icon.LOCK)
        Divide()
        Label("A report goes to whoever runs this server" + (if (message != null) ", together with this message." else ".") + " What is it about?", style = Type.small)
        Complaint.entries.forEach { r -> Pick(r.title, r == reason, { reason = r }, Modifier.fillMaxWidth()) }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Action("Never mind", { open = false; onDone() }, Modifier.weight(1f))
            Action("Report and block", { reason?.let { controller.circle.report(person, it, message, block = true) }; onDone() }, Modifier.weight(1f), Emphasis.MAIN, enabled = reason != null && !state.busy)
        }
    }
}

// ---- Messages

@Composable
fun ChatScreen(state: GameState, controller: Controller) {
    val person = state.circle.open ?: return
    val c = LocalColours.current
    val chat = state.circle.chats[person.id].orEmpty()
    val saying = state.circle.saying.filter { it.to == person.id }
    var text by rememberSaveable(person.id) { mutableStateOf("") }
    var about by remember(person.id) { mutableStateOf<Message?>(null) }
    val scroll = rememberScrollState()
    // The newest words are always in sight.
    LaunchedEffect(chat.size, saying.size) { scroll.scrollTo(Int.MAX_VALUE) }
    fun send() { controller.circle.say(text); text = "" }
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            TopLine(person.name, controller::back) { if (person.awake) Mark(Icon.CHECK, "Playing now", colour = c.party) }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = Space.wide, vertical = Space.small), Arrangement.spacedBy(Space.small)) {
                Label("Only the two of you see this in the game. Whoever runs the server could read it as well, so write nothing secret.", style = Type.small, colour = c.quiet)
                if (chat.isEmpty() && saying.isEmpty()) Label("Nothing yet. Japanese is welcome, and so are mistakes.", colour = c.quiet)
                chat.forEachIndexed { i, m ->
                    val before = chat.getOrNull(i - 1)
                    // The hour stands above the first message after a pause.
                    if (before == null || before.ago - m.ago > 1800) Label(ago(m.ago), Modifier.fillMaxWidth().padding(top = Space.small), Type.small, c.quiet, TextAlign.Center)
                    Bubble(m.text, m.mine, if (m.mine) null else ({ about = m }))
                    if (about == m) Trouble(person, m, state, controller) { about = null }
                }
                saying.forEach { Bubble(it.text, true, null, waits = true) }
            }
            if (!state.circle.connected) Mark(Icon.AWAY, "No connection. What you write is sent later.", Modifier.padding(horizontal = Space.wide), c.warning)
            Row(Modifier.padding(horizontal = Space.wide).padding(bottom = Space.normal, top = Space.tiny), Arrangement.spacedBy(Space.small), Alignment.Bottom) {
                Field(text, { text = it.take(CircleDesk.MESSAGE) }, if (text.length > CircleDesk.MESSAGE - 80) "Message, ${CircleDesk.MESSAGE - text.length} letters left" else "Message", Modifier.weight(1f), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send)) { send() }
                Action("Send", ::send, emphasis = Emphasis.MAIN, enabled = text.isNotBlank())
            }
        }
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean, onHold: (() -> Unit)?, waits: Boolean = false) = Row(Modifier.fillMaxWidth(), if (mine) Arrangement.End else Arrangement.Start) {
    val c = LocalColours.current
    val shape = Modifier.widthIn(max = 420.dp).clip(Shapes.button).background(if (mine) c.primary else c.surface).border(1.5.dp, if (mine) c.primary else c.line, Shapes.button)
    Column(
        (if (onHold == null) shape else shape.clickable(onClickLabel = "Block or report", onClick = onHold)).semantics(mergeDescendants = true) { contentDescription = (if (mine) "You: " else "") + text }.padding(horizontal = Space.normal, vertical = Space.small),
    ) {
        Label(text, colour = if (mine) c.onPrimary else c.text)
        if (waits) Label("On its way", style = Type.small, colour = c.onPrimary)
    }
}

// ---- Trades and gifts

/** Both sides of a trade, or a present. Whatever is put on the table leaves the bag at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradeScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Trade with ${state.circle.open?.name.orEmpty()}", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val person = state.circle.open ?: return@Page
    val c = LocalColours.current
    val world = controller.world
    val content = world.content
    var item by rememberSaveable { mutableStateOf<String?>(null) }
    var count by rememberSaveable { mutableIntStateOf(1) }
    var wants by rememberSaveable { mutableStateOf<String?>(null) }
    var wanted by rememberSaveable { mutableIntStateOf(10) }
    var search by rememberSaveable { mutableStateOf("") }
    val mine = hero.bag.keys.mapNotNull(content::find).filter { it.tradable }.sortedWith(compareBy({ it.kind }, { it.name }))
    val have = item?.let { world.spare(hero, it) } ?: 0
    Problem(state)
    Sides(
        wide,
        left = {
            Heading("You give")
            if (mine.isEmpty() && hero.coins == 0) Label("You carry nothing that could be given away.", colour = c.quiet)
            // Once something is chosen, the rest of the bag makes room for the other side.
            val picked = item
            if (picked != null && have > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
                Thing(picked, content, 64.dp)
                Column(Modifier.weight(1f)) { Label(if (picked == COINS) "Coins" else content.item(picked).name, style = Type.strong); Label("You have $have", style = Type.small, colour = c.quiet) }
                Action("Something else", { item = null })
            } else Things((if (hero.coins > 0) listOf(COINS) else emptyList()) + mine.map { it.id }, item, content, { if (it == COINS) hero.coins else hero.count(it) }) { item = it; count = if (it == COINS) minOf(10, hero.coins) else 1 }
            item?.let { Stepper(amount(it, count, content), count, minOf(have, MOST_TRADED), if (it == COINS) 5 else 1) { n -> count = n } }
        },
        right = {
            Heading("You would like")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
                Pick("Nothing, it is a gift", wants == null, { wants = null })
                if (item != COINS) Pick("Coins", wants == COINS, { wants = COINS; wanted = 10 })
                wants?.takeIf { it != COINS }?.let { w -> Pick(content.item(w).name, true, {}) }
            }
            Field(search, { search = it.take(24) }, "Or something else, by its name")
            // Quality is part of the name, so the plain things come first.
            if (search.trim().length >= 2) content.items.values.filter { it.tradable && it.name.contains(search.trim(), ignoreCase = true) && it.id != item }.sortedBy { it.name.length }.take(6).let { hits ->
                if (hits.isEmpty()) Label("Nothing with this name can be traded.", style = Type.small, colour = c.quiet)
                Things(hits.map { it.id }, wants, content, { 1 }, named = true) { wants = it; wanted = 1; search = "" }
            }
            wants?.let { Stepper(amount(it, wanted, content), wanted, MOST_TRADED, if (it == COINS) 5 else 1) { n -> wanted = n } }
            val fine = item != null && count in 1..have
            val gift = wants == null
            Action(
                if (gift) "Give it" else "Offer it",
                { item?.let { i -> if (gift) { controller.give(i, count, "", person.id); controller.open(Screen.PERSON) } else controller.circle.offer(person, i, count, wants!!, wanted) } },
                Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = fine && !(gift && item == COINS), icon = if (gift) Icon.GIFT else Icon.TRADE,
                note = if (item == null) "Choose something first" else if (gift && item == COINS) "Coins only change hands in a trade" else null,
            )
            Label(if (gift) "${person.name} finds it on the page of their friends." else "It stays on the table until ${person.name} answers, for a week at most. You can take it back before that.", style = Type.small, colour = c.quiet)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Things(items: List<String>, chosen: String?, content: Content, count: (String) -> Int, named: Boolean = false, onPick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
    val c = LocalColours.current
    items.forEach { id ->
        val name = if (id == COINS) "Coins" else content.item(id).name
        Column(
            Modifier.clip(Shapes.field).background(if (id == chosen) c.primary else c.background).clickable(role = Role.RadioButton) { onPick(id) }.semantics(mergeDescendants = true) { contentDescription = "$name, ${count(id)}" }.padding(3.dp).then(if (named) Modifier.widthIn(max = 104.dp) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (id == COINS) Box { Thing(id, content, 56.dp); Label("${count(id)}", Modifier.align(Alignment.BottomEnd).padding(3.dp).clip(Shapes.bar).background(c.surface).padding(horizontal = 5.dp), Type.smallStrong) } else ItemPicture(content.item(id), count = count(id))
            if (named) Label(name, style = Type.small, colour = if (id == chosen) c.onPrimary else c.text, align = TextAlign.Center)
        }
    }
}

/** An amount that can be changed in small and in large steps. */
@Composable
private fun Stepper(text: String, value: Int, most: Int, step: Int, onChange: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
    IconAction(Icon.MINUS, "Less", { onChange((value - step).coerceIn(1, maxOf(1, most))) })
    Label(text, Modifier.weight(1f), Type.strong, align = TextAlign.Center)
    IconAction(Icon.PLUS, "More", { onChange((if (value == 1 && step > 1) step else value + step).coerceIn(1, maxOf(1, most))) })
}

// ---- A visit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisitScreen(state: GameState, controller: Controller) {
    val person = state.circle.open ?: return
    val sheet = person.sheet ?: return
    val c = LocalColours.current
    val content = controller.world.content
    val home = content.places.values.first { it.home }
    val art = LocalArt.current
    val figure = remember(art, person.card) { person.card?.let { art.figure(it.appearance, content) } }
    val pets = sheet.pets.filter { it.size == 4 && it[0] in content.pets }
    Outside(
        "The house of ${person.name}", controller::back, null, home, state,
        actors = { view -> listOfNotNull(figure?.let { Actor("", view.centre - 60f, 412f, 1.42f, lean = -16f, figure = it) }) + pets.take(3).mapIndexed { i, p -> Actor(content.pets.getValue(p[0]).art, view.centre + 40f + 82f * i, 420f - 14f * (i % 2), 1.0f, contact = 0.8f, variant = p[3].ifEmpty { null }) } },
    ) {
        Label("This is how it looked when ${person.name} last played.", style = Type.small, colour = c.quiet)
        if (sheet.rooms.isEmpty()) Label("There is only the one room so far, and a lot of space around it.")
        else {
            Heading("Rooms")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalArrangement = Arrangement.spacedBy(Space.small)) { sheet.rooms.mapNotNull(content.rooms::get).forEach { Mark(Icon.HOUSE, it.name, colour = c.text) } }
        }
        val shelf = sheet.shelf.mapNotNull(content::find)
        if (shelf.isNotEmpty()) {
            Heading("In the alcove")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalArrangement = Arrangement.spacedBy(Space.small)) { shelf.forEach { Shown(it) } }
        }
        val beds = sheet.beds.mapNotNull(content::find)
        if (beds.isNotEmpty()) {
            Heading("In the garden")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalArrangement = Arrangement.spacedBy(Space.small)) { beds.forEach { Shown(it) } }
        }
        if (pets.isNotEmpty()) {
            Heading("Who else lives here")
            pets.forEach { p -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
                PetPicture(content.pets.getValue(p[0]), Mate(p[1], coat = p[3].ifEmpty { null }))
                Column { Label(p[1], style = Type.strong); Label("${content.kindOf(content.pets.getValue(p[0]))}, level ${p[2]}", style = Type.small, colour = c.quiet) }
            } }
        }
    }
}

@Composable
private fun Shown(item: Item) = Column(Modifier.widthIn(max = 96.dp), Arrangement.spacedBy(Space.tiny), Alignment.CenterHorizontally) { ItemPicture(item, size = 64.dp); Label(item.name, style = Type.small, align = TextAlign.Center) }

// ---- The own page

private val Audience.title: String get() = when (this) { Audience.EVERYONE -> "Everyone"; Audience.FRIENDS -> "Friends"; Audience.NOBODY -> "Nobody" }

@Composable
private fun Choices(title: String, note: String, options: List<Audience>, now: Audience, enabled: Boolean, onPick: (Audience) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
    Label(title, style = Type.strong)
    Label(note, style = Type.small, colour = LocalColours.current.quiet)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { options.forEach { a -> Pick(a.title, a == now, { if (enabled && a != now) onPick(a) }, Modifier.weight(1f)) } }
}

@Composable
fun MeScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Your page", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val view = state.circle
    val me = view.me
    val circle = controller.circle
    if (view.circle == null) return@Page Mark(Icon.AWAY, "Your page needs a connection.", colour = c.warning)
    var name by rememberSaveable(me.handle) { mutableStateOf(me.handle.orEmpty()) }
    var about by rememberSaveable(me.about) { mutableStateOf(me.about) }
    Problem(state)
    Sides(
        wide,
        left = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
                Portrait(hero.appearance, size = 64.dp, me = true)
                Column(Modifier.weight(1f)) { Label(hero.name, style = Type.heading); Label("ID ${me.tag.spelled()}", style = Type.small, colour = c.quiet) }
            }
            Field(name, { name = it.lowercase().filter { l -> l in 'a'..'z' || l in '0'..'9' || l == '_' }.take(16) }, "User name", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done))
            if (name != me.handle.orEmpty()) Action("Use this name", { circle.handle(name) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = name.length >= 3 && !state.busy)
            Label("With it friends find you more easily. It is not your real name, and it can change once in thirty days.", style = Type.small, colour = c.quiet)
            Field(about, { about = it.take(CircleDesk.ABOUT) }, "A few words about you")
            if (about != me.about) Action("Save the words", { circle.profile(about = about) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy)
            Heading("A new phone")
            Label("If this device is lost, a code brings your character back. Write it down on paper. Whoever has it can play as you.", style = Type.small, colour = c.quiet)
            if (view.recovery != null) Panel(special = true) {
                view.recovery!!.chunked(10).forEach { row -> Label(row.chunked(5).joinToString("  "), Modifier.fillMaxWidth(), Type.heading, align = TextAlign.Center) }
                Label("It works until you make a new one.", Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center)
            } else Action(if (me.recovery) "Make a new code" else "Make a code", circle::makeRecovery, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Icon.LOCK, note = if (me.recovery) "The old one stops working" else null)
        },
        right = {
            Heading("Who sees what")
            Choices("Finding you by your user name", "Your ID always works, because only you hand it out.", listOf(Audience.EVERYONE, Audience.NOBODY), me.byName, !state.busy) { circle.profile(byName = it) }
            Choices("Your page", "Your figure, your words, your numbers and your house.", Audience.entries, me.profile, !state.busy) { circle.profile(profile = it) }
            Choices("When and where you play", "Whether you are here, and at which place.", listOf(Audience.FRIENDS, Audience.NOBODY), me.presence, !state.busy) { circle.profile(presence = it) }
            Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                Label("What you have learned", style = Type.strong)
                Label("Lessons, chapters and words on your page, for whoever may see it.", style = Type.small, colour = c.quiet)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { listOf(true to "Show it", false to "Keep it private").forEach { (on, text) -> Pick(text, state.study.shares == on, { controller.desk.shares(on) }, Modifier.weight(1f)) } }
            }
            val blocked = view.circle?.blocked.orEmpty()
            if (blocked.isNotEmpty()) {
                Heading("Blocked")
                blocked.forEach { b -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) { Label(b.name + (b.handle?.let { " @$it" } ?: ""), Modifier.weight(1f)); Action("Unblock", { circle.block(b.id, false) }, enabled = !state.busy) } }
            }
            Gone(hero, state, controller)
        },
    )
}

/** The way out, for good. What was learned stays on the device, because it belongs to nobody else. */
@Composable
private fun Gone(hero: Hero, state: GameState, controller: Controller) {
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = Space.section), Arrangement.spacedBy(Space.small)) {
        if (!asking) Action("Delete everything on the server", { asking = true }, Modifier.fillMaxWidth())
        else Panel(special = true) {
            Label("${hero.name} disappears from the server and from this device: the save, your page, friends, messages, gifts and trades. Nobody can bring any of it back. Only your lessons stay on this device.")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action("Keep playing", { asking = false }, Modifier.weight(1f), Emphasis.MAIN)
                Action("Delete everything", controller::deleteAccount, Modifier.weight(1f), enabled = !state.busy)
            }
        }
    }
}

// ---- A party

/** First who is called, then who has come. */
@Composable
fun PartyScreen(state: GameState, controller: Controller, wide: Boolean) {
    val hero = state.hero ?: return
    val party = state.circle.party
    val content = controller.world.content
    val foe = party?.foe ?: state.circle.calling ?: return
    val place = content.foes[foe]?.first ?: content.place(content.cave(foe).place)
    val art = LocalArt.current
    // Everybody who is there stands around the fire.
    val looks = party?.members?.mapNotNull { it.fighter?.appearance }?.ifEmpty { null } ?: listOf(hero.appearance)
    val figures = remember(art, looks) { looks.map { art.figure(it, content) } }
    Outside(
        gatheringName(foe, content).replaceFirstChar { it.uppercase() }, controller::back, null, place, state,
        actors = { view ->
            val spots = listOf(-150f, 90f, -72f, 168f)
            figures.take(4).mapIndexed { i, f -> Actor("", view.centre + spots[i] * minOf(1f, view.visible / 440f), if (i < 2) 412f else 384f, 1.42f, lean = -16f, flip = i % 2 == 1, figure = f) } + Actor("campfire", view.centre + 6f, 418f, 1.2f, contact = 0.8f)
        },
    ) { if (party == null) Calling(foe, state, hero, controller) else Gathering(party, state, controller) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Calling(foe: String, state: GameState, hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val content = controller.world.content
    var chosen by rememberSaveable { mutableStateOf(listOfNotNull(state.circle.person?.id?.takeIf { state.circle.friend(it) != null })) }
    val open = controller.gatherings(hero)
    if (open.size > 1) {
        Label("What for?", style = Type.smallStrong, colour = c.quiet)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) { open.forEach { id -> Pick(if (id in content.foes) content.foes.getValue(id).second.name else runName(id, content), id == foe, { controller.circle.prepare(id) }) } }
    }
    Label("Whom do you call?", style = Type.heading)
    val friends = state.circle.friends.sortedWith(compareByDescending<Person> { it.awake }.thenBy { it.idle ?: Int.MAX_VALUE }.thenBy { it.name })
    if (friends.isEmpty()) Label("You have no friends in the game yet. All of this can be done alone.", colour = c.quiet)
    friends.forEach { f ->
        val on = f.id in chosen
        Pick(f.name, on, { chosen = if (on) chosen - f.id else chosen + f.id }, Modifier.fillMaxWidth(), note = standing(f, content))
    }
    Label("At most four of you can go, and the enemies grow with your number. You can call more than three, and whoever comes first comes along. Guests keep what they find, and stand again where they were when it is over.", style = Type.small, colour = c.quiet)
    Problem(state)
    Action(if (state.busy) "Calling" else "Call them", { controller.callParty(foe, friends.filter { it.id in chosen }) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = chosen.isNotEmpty() && !state.busy, icon = Icon.TWO)
}

@Composable
private fun ColumnScope.Gathering(party: PartyRun, state: GameState, controller: Controller) {
    val c = LocalColours.current
    val members = party.members
    if (party.gone) {
        Label("This party is over.", style = Type.heading)
        Label("Whoever called it has gone, or it began without you.", colour = c.quiet)
        Action("Back", controller::back, Modifier.fillMaxWidth(), Emphasis.MAIN)
        return
    }
    Label(if (party.host) "Who is here" else "Waiting for ${members.firstOrNull()?.name ?: "the start"}", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.heading)
    members.forEach { m ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
            m.fighter?.let { Portrait(it.appearance, me = m.seat == party.seat) }
            Column(Modifier.weight(1f)) {
                Label(if (m.seat == party.seat) "You" else m.name, style = Type.strong)
                m.fighter?.let { Label("Level ${it.level}", style = Type.small, colour = c.quiet) }
            }
            if (m.idleSeconds >= 12) Mark(Icon.AWAY, "Away") else Mark(Icon.CHECK, "Ready", colour = c.party)
        }
    }
    val free = party.info.size - members.size
    if (free > 0) Label(if (free == 1) "One place is free." else "$free places are free.", style = Type.small, colour = c.quiet)
    if (party.host && party.called.isNotEmpty()) party.called.filter { n -> members.none { it.name == n } }.takeIf { it.isNotEmpty() }?.let { Label("Called and not here yet: ${it.joinToString(", ")}. They see it on the page of their friends.", style = Type.small, colour = c.quiet) }
    Problem(state)
    if (party.host) Action(if (members.size < 2) "Waiting for somebody" else if (state.busy) "Starting" else "Begin with ${members.size} of you", controller.circle::start, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = members.size >= 2 && !state.busy, icon = Icon.CHECK)
    else Label("${members.firstOrNull()?.name ?: "The host"} decides when it begins.", colour = c.quiet)
    Action(if (party.host) "Send everybody home" else "Go again", controller.circle::leaveParty, Modifier.fillMaxWidth(), enabled = !state.busy)
}
