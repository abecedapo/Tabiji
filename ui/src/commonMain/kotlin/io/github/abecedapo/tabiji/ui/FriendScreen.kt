package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.world.Gift

@Composable
fun FriendScreen(state: GameState, controller: Controller, platform: Platform) = Page("Friend", controller::back) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    if (!state.online) {
        Label("This build has no server, so nobody can join you. The whole journey works alone.")
        return@Page
    }
    if (!state.friend.connected) Mark(Icon.AWAY, "No connection right now. Everything you do is kept and sent later.", colour = c.warning)
    val waiting = controller.world.waiting(hero, state.friend.gifts)
    if (hero.friend == null) Alone(state, controller, platform) else Together(state, controller)
    if (waiting.isNotEmpty()) {
        Heading(if (waiting.size == 1) "A gift for you" else "${waiting.size} gifts for you")
        waiting.forEach { Wrapped(it, controller) }
    }
    val sent = state.friend.gifts.filter { it.mine }.takeLast(5).reversed()
    if (sent.isNotEmpty() || hero.outbox.isNotEmpty()) {
        Heading("You gave")
        Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            hero.outbox.forEach { p -> Given("${p.count} ${controller.world.content.item(p.item).name}", "On its way") }
            sent.forEach { g -> controller.world.content.items[g.item]?.let { Given("${g.count} ${it.name}", if (g.taken) "Opened" else "Not opened yet") } }
        }
    }
    if (hero.friend != null) Leave(hero.friend?.name.orEmpty(), state, controller)
}

@Composable
private fun Given(what: String, status: String) = Row(horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
    Label(what, Modifier.weight(1f))
    Label(status, style = Type.small, colour = LocalColours.current.quiet)
}

/** A code for the friend, or a field for theirs. */
@Composable
private fun Alone(state: GameState, controller: Controller, platform: Platform) {
    val c = LocalColours.current
    var code by rememberSaveable { mutableStateOf("") }
    val own = state.friend.code
    Label("You do not need anybody for this journey. If a friend joins, new tasks that one of you finishes count for both, and you can fight and read side by side, send each other things and explain signs to each other.")
    if (own == null) Action(if (state.busy) "Connecting" else "Invite your friend", controller::inviteFriend, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy, icon = Icon.TWO)
    else Panel(special = true) {
        Label("Your code", Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center)
        Label(own, Modifier.fillMaxWidth(), Type.code, align = TextAlign.Center)
        Label("Your friend enters it on this same page. It works for three days, and you can keep playing.", style = Type.small, colour = c.quiet, align = TextAlign.Center)
        Action(platform.shareLabel, { platform.share(own, false) }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    }
    Label("Or enter the code you got", Modifier.padding(top = Space.small), Type.strong)
    CodeField(code, 6, "Code from your friend") { code = it }
    Problem(state)
    Action(if (state.busy) "Connecting" else "Travel together", { controller.acceptFriend(code) }, Modifier.fillMaxWidth(), enabled = code.length == 6 && !state.busy)
}

@Composable
fun CodeField(code: String, length: Int, label: String, onChange: (String) -> Unit) = Field(
    code, { typed -> onChange(typed.uppercase().filter { it.isLetterOrDigit() }.take(length)) }, label, style = Type.code, align = TextAlign.Center,
    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
)

@Composable
private fun Together(state: GameState, controller: Controller) {
    val c = LocalColours.current
    val bond = state.hero?.friend ?: return
    val letter = state.friend.letter
    val friend = letter?.friend
    val art = LocalArt.current
    val content = controller.world.content
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
        val frame = Modifier.size(150.dp, 160.dp).clip(Shapes.button).background(c.field).padding(Space.small)
        if (friend != null) FigurePicture(remember(art, friend.appearance) { art.figure(friend.appearance, content) }, "What ${friend.name} looks like now", frame)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
            Label(friend?.name ?: bond.name, style = Type.heading)
            if (friend != null) Label("Level ${friend.level}", style = Type.strong)
            if (friend != null && letter.idle < 1_000_000) {
                if (state.friendAwake) {
                    Mark(Icon.CHECK, "Playing now", colour = c.party)
                    content.places[friend.place]?.let { Mark(Icon.MAP, it.name) }
                } else Mark(Icon.AWAY, "Last seen ${ago(letter.idle)}")
            }
        }
    }
    letter?.callsTo?.let { FriendCalls(state, controller) }
    if (friend != null && friend.lessons.isNotEmpty()) Mark(
        Icon.LEARN, controller.desk.teacher.lessons.chapters.map { ch -> ch to ch.lessons.count { it.id in friend.lessons } }.filter { it.second > 0 }
            .joinToString(", ", "Learned: ") { (ch, n) -> if (n == ch.lessons.size) "all of ${ch.title.lowercase()}" else "$n of ${ch.lessons.size} lessons of ${ch.title.lowercase()}" },
    )
    Action("Give something from your bag", { controller.open(Screen.BAG) }, Modifier.fillMaxWidth(), icon = Icon.GIFT)
    val shared = state.hero.done.filter { it.by != null && it.step in content.steps }.takeLast(4).reversed()
    if (shared.isNotEmpty()) {
        Heading("Done for both of you")
        shared.forEach { Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            IconMark(Icon.CHECK, c.party, size = Sizes.smallIcon)
            Label(content.steps.getValue(it.step).second.told, style = Type.small)
        } }
    }
}

private fun ago(seconds: Int) = when {
    seconds < 90 -> "a minute ago"
    seconds < 3600 -> "${seconds / 60} minutes ago"
    seconds < 7200 -> "an hour ago"
    seconds < 86_400 -> "${seconds / 3600} hours ago"
    seconds < 172_800 -> "yesterday"
    else -> "${seconds / 86_400} days ago"
}

@Composable
private fun Wrapped(gift: Gift, controller: Controller) = Panel(special = true) {
    val item = controller.world.content.item(gift.item)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        ItemPicture(item, count = gift.count)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.strong)
            if (gift.note.isNotBlank()) Label("\u201C${gift.note}\u201D", style = Type.small)
        }
        Action("Take it", { controller.unwrap(gift) }, emphasis = Emphasis.MAIN)
    }
}

@Composable
private fun Leave(friend: String, state: GameState, controller: Controller) {
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = Space.section), Arrangement.spacedBy(Space.small)) {
        if (!asking) Action("Travel alone again", { asking = true }, Modifier.fillMaxWidth())
        else Panel(special = true) {
            Label("Stop travelling with $friend? Both of you keep everything you have. New tasks no longer count for the other.")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Action("Stay together", { asking = false }, Modifier.weight(1f))
                Action("Travel alone", { controller.leaveFriend(); asking = false }, Modifier.weight(1f), Emphasis.MAIN, enabled = !state.busy)
            }
        }
        Problem(state)
    }
}
