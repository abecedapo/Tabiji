package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Being
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Rarity
import io.github.abecedapo.tabiji.world.World
import kotlinx.coroutines.delay

val LocalContent = staticCompositionLocalOf<Content> { error("Content is missing") }

private class Section(val screen: Screen, val icon: Icon, val name: String)

private val Sections = listOf(
    Section(Screen.WORLD, Icon.WORLD, "World"), Section(Screen.LEARN, Icon.LEARN, "Learn"), Section(Screen.JOURNAL, Icon.JOURNAL, "Journal"),
    Section(Screen.BAG, Icon.BAG, "Bag"), Section(Screen.HERO, Icon.HERO, "Hero"),
)

/** From this width on there is room for two columns and a rail. */
val WideFrom = 760.dp

/** Pages below a section keep the section's mark in the navigation. */
private fun Screen.home(): Screen = when (this) {
    Screen.MAP, Screen.SHOP, Screen.FRIEND, Screen.FRIENDS, Screen.PEOPLE, Screen.PERSON, Screen.VISIT, Screen.CHAT, Screen.TRADE, Screen.PARTY, Screen.ME, Screen.FISHING, Screen.GATHERING, Screen.WORKSHOP, Screen.DIGGING, Screen.TRACKING, Screen.KITCHEN, Screen.KETTLE, Screen.ORDERS, Screen.HOUSE, Screen.MUSEUM, Screen.PETS, Screen.TAMING -> Screen.WORLD
    Screen.BOOK, Screen.CONTESTS, Screen.CONTEST, Screen.DUELS, Screen.FEATS -> Screen.JOURNAL
    Screen.CHART, Screen.RESULT, Screen.KNOWN, Screen.PAGES, Screen.CARDS, Screen.LESSONS, Screen.PRACTICE -> Screen.LEARN
    Screen.MORE, Screen.POINTS, Screen.DEVICE -> Screen.HERO
    else -> this
}

/** A gift, a call, a question or a message from somebody. */
fun GameState.friendWaits(world: World): Boolean =
    hero?.let { world.waiting(it, friend.gifts).isNotEmpty() } == true || friend.letter?.callsTo != null || friend.letter?.helps.orEmpty().any { !it.mine && it.text == null } || circle.waits

/** The sections of the game around the current page: below it on a phone, beside it on a computer. */
@Composable
fun Frame(state: GameState, controller: Controller, page: @Composable (wide: Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val c = LocalColours.current
    val wide = maxWidth >= WideFrom
    val waiting = mapOf(
        Screen.HERO to ((state.hero?.points ?: 0) > 0),
        Screen.WORLD to state.friendWaits(controller.world),
        Screen.LEARN to remember(state.study, state.day) { controller.desk.teacher.due(state.study, state.day).isNotEmpty() },
        Screen.JOURNAL to (state.hero?.let { h -> controller.world.decision(h)?.let { it.id !in h.votes } } == true),
    )
    // Five names share the width of a phone, so here the letters grow only a little.
    val here = LocalDensity.current
    val calm = Density(here.density, minOf(here.fontScale, 1.15f))
    val entries: @Composable (Modifier) -> Unit = { m ->
        CompositionLocalProvider(LocalDensity provides calm) {
            Sections.forEach { Tab(it, state.screen.home() == it.screen, waiting[it.screen] == true, { controller.open(it.screen) }, m) }
        }
    }
    if (wide) {
        Row {
            Column(Modifier.fillMaxHeight().width(88.dp).background(c.surface).verticalScroll(rememberScrollState()).padding(vertical = Space.small), Arrangement.spacedBy(Space.tiny)) {
                entries(Modifier.fillMaxWidth())
            }
            Box(Modifier.width(1.5.dp).fillMaxHeight().background(c.line))
            Box(Modifier.weight(1f).fillMaxHeight()) { page(true) }
        }
    } else {
        Column {
            Box(Modifier.weight(1f).fillMaxWidth()) { page(false) }
            Divide()
            Row(Modifier.background(c.surface).padding(horizontal = Space.tiny)) { entries(Modifier.weight(1f)) }
        }
    }
    Messages(state, controller, Modifier.align(Alignment.BottomCenter).padding(start = if (wide) 88.dp else 0.dp, bottom = if (wide) Space.wide else 72.dp))
}

@Composable
private fun Tab(section: Section, here: Boolean, waiting: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = LocalColours.current
    val ink = if (here) c.primary else c.quiet
    Column(
        modifier.heightIn(min = 60.dp).selectable(here, role = Role.Tab, onClick = onClick)
            .semantics { if (waiting) contentDescription = "${section.name}, something is waiting" },
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Box {
            IconMark(section.icon, ink)
            if (waiting) Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(CircleShape).background(c.special).border(1.5.dp, c.surface, CircleShape))
        }
        Label(section.name, style = if (here) Type.smallStrong else Type.small, colour = ink, align = TextAlign.Center, maxLines = 1)
    }
}

/** What just happened, for a few seconds. It never covers the navigation and can be tapped away. */
@Composable
private fun Messages(state: GameState, controller: Controller, modifier: Modifier) {
    if (state.news.isEmpty()) return
    val c = LocalColours.current
    val content = LocalContent.current
    LaunchedEffect(state.newsId) {
        delay(3500L + 900L * state.news.size.coerceAtMost(6))
        controller.dismissNews(state.newsId)
    }
    Column(
        modifier.padding(horizontal = Space.wide).widthIn(max = 460.dp).fillMaxWidth().clip(Shapes.button).background(c.surface).border(1.5.dp, c.special, Shapes.button)
            .clickable(onClickLabel = "Close") { controller.dismissNews(state.newsId) }
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(Space.normal),
        Arrangement.spacedBy(Space.tiny),
    ) { state.news.sortedByDescending { it.line(content).weight }.take(6).forEach { Happened(it.line(content)) } }
}

/** A small page over the current one. A tap beside it or the way back closes it. */
@Composable
fun BoxScope.SheetPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalColours.current
    Box(Modifier.matchParentSize().background(c.veil).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = onClose))
    BoxWithConstraints(Modifier.matchParentSize().padding(Space.normal), Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = maxHeight * 0.86f).clip(Shapes.button).background(c.background).pointerInput(Unit) { detectTapGestures { } }
                .semantics { paneTitle = title }.padding(start = Space.page, end = Space.small, top = Space.small, bottom = Space.wide),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(title, Modifier.weight(1f), Type.heading)
                IconAction(Icon.FALLEN, "Close", onClose)
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(end = Space.normal), Arrangement.spacedBy(Space.wide), content = content)
        }
    }
}

/** How wide a column of text and buttons gets on a large screen. */
val TextWidth = 560.dp

/** A page with a title, for everything that is read from top to bottom. */
@Composable
fun Page(title: String, onBack: (() -> Unit)?, width: Dp = TextWidth, end: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = width).fillMaxSize()) {
            if (onBack != null) TopLine(title, onBack) { end() }
            else Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Space.page, end = Space.small), verticalAlignment = Alignment.CenterVertically) {
                Label(title, Modifier.weight(1f), Type.heading, maxLines = 1)
                end()
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.page, vertical = Space.normal),
                verticalArrangement = Arrangement.spacedBy(Space.wide), content = content,
            )
        }
    }

/** The head of a person, or the whole of a thing, in a round field. */
@Composable
fun Portrait(being: Being, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val c = LocalColours.current
    Picture(being.art, null, modifier.size(size).clip(CircleShape).background(c.field).border(1.5.dp, c.line, CircleShape).padding(if (being.person) 0.dp else size / 7), head = being.person)
}

@Composable
fun Portrait(who: Appearance, modifier: Modifier = Modifier, size: Dp = 48.dp, me: Boolean = false) {
    val c = LocalColours.current
    val art = LocalArt.current
    val content = LocalContent.current
    val figure = remember(art, who) { art.figure(who, content) }
    FigurePicture(figure, null, modifier.size(size).clip(CircleShape).background(c.field).border(if (me) 2.5.dp else 1.5.dp, if (me) c.primary else c.line, CircleShape), head = true)
}

/** An item as a picture on its field. The edge and the word below tell the rarity, never the colour alone. */
@Composable
fun ItemPicture(item: Item, modifier: Modifier = Modifier, size: Dp = 56.dp, count: Int = 1) {
    val c = LocalColours.current
    Box(modifier.size(size)) {
        Picture(
            item.art, null,
            Modifier.fillMaxSize().clip(Shapes.field).background(c.field).border(1.5.dp, if (item.rarity == Rarity.COMMON) c.line else rarityColour(item.rarity), Shapes.field).padding(size / 8),
            item.variant,
        )
        if (count > 1) Label("$count", Modifier.align(Alignment.BottomEnd).padding(3.dp).clip(Shapes.bar).background(c.surface).padding(horizontal = 5.dp), Type.smallStrong)
    }
}

@Composable
fun rarityColour(rarity: Rarity) = when (rarity) {
    Rarity.COMMON -> LocalColours.current.quiet
    Rarity.UNCOMMON -> LocalColours.current.party
    Rarity.RARE -> LocalColours.current.special
    Rarity.EPIC -> LocalColours.current.stance
    Rarity.LEGENDARY -> LocalColours.current.warning
}

val Rarity.title: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

/** A question that has to be answered before anything is lost. */
@Composable
fun Confirm(question: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = Panel(special = true) {
    Label(question)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Action("Keep it", onNo, Modifier.weight(1f))
        Action(yes, onYes, Modifier.weight(1f), Emphasis.MAIN)
    }
}

@Composable
fun Problem(state: GameState) {
    state.problem?.let { Label(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.small, LocalColours.current.error) }
}
