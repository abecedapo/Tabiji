package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    colour: Color = LocalColours.current.text,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, style.copy(color = colour, textAlign = align), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** MAIN is what most people will do next. There is at most one group of them on a screen. */
enum class Emphasis { MAIN, NORMAL }

/** The only button of the game. The icon stands above the text when [tall]. */
@Composable
fun Action(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: Emphasis = Emphasis.NORMAL,
    enabled: Boolean = true,
    chosen: Boolean = false,
    icon: Icon? = null,
    tall: Boolean = false,
    word: String? = null,
    note: String? = null,
    key: String? = null,
) {
    val c = LocalColours.current
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val filled = chosen || (enabled && emphasis == Emphasis.MAIN)
    val fill = (if (filled) c.primary else c.surface).let { if (pressed) lerp(it, c.text, 0.14f) else it }
    val ink = if (filled) c.onPrimary else if (enabled) c.text else c.quiet
    val edge = if (filled) fill else c.line
    val body = modifier
        .heightIn(min = if (emphasis == Emphasis.MAIN || tall) Sizes.main else Sizes.other)
        .clip(Shapes.button)
        .background(if (enabled || filled) fill else Color.Transparent)
        .border(1.5.dp, edge, Shapes.button)
        .clickable(press, null, enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = Space.small, vertical = 6.dp)
    val words: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (word != null) Label(word, style = Type.word, colour = ink, align = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(text, Modifier.weight(1f, fill = false), if (word == null) Type.strong else Type.small, ink, TextAlign.Center, maxLines = 2)
                if (key != null) Label(key, Modifier.border(1.dp, lerp(ink, fill, 0.5f), Shapes.bar).padding(horizontal = 6.dp), Type.small, ink)
            }
            if (note != null) Label(note, style = Type.small, colour = if (filled) ink else c.quiet, align = TextAlign.Center)
        }
    }
    val mark: @Composable () -> Unit = { (if (chosen) Icon.CHECK else icon)?.let { IconMark(it, ink, size = if (tall) Sizes.icon else 20.dp) } }
    if (tall) {
        Column(body, Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { mark(); words() }
    } else {
        Row(body, Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally), Alignment.CenterVertically) { mark(); words() }
    }
}

/** An icon that can be pressed. Always 48 dp, however small it looks. */
@Composable
fun IconAction(icon: Icon, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, on: Boolean = false) {
    val c = LocalColours.current
    Box(
        modifier.size(48.dp).clip(Shapes.button).clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { IconMark(icon, if (on) c.primary else c.text) }
}

/** A line that leads to another screen. */
@Composable
fun Entry(text: String, icon: Icon, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null) {
    val c = LocalColours.current
    Row(
        modifier.fillMaxWidth().heightIn(min = Sizes.main).clip(Shapes.field).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal),
    ) {
        IconMark(icon, c.text)
        Column(Modifier.weight(1f)) {
            Label(text, style = Type.strong)
            if (note != null) Label(note, style = Type.small, colour = c.quiet)
        }
        IconMark(Icon.NEXT, c.quiet, size = 20.dp)
    }
}

@Composable
fun Bar(value: Int, max: Int, colour: Color, modifier: Modifier = Modifier, height: Dp = Sizes.bar) {
    val c = LocalColours.current
    Box(modifier.height(height).clip(Shapes.bar).background(c.line)) {
        Box(Modifier.fillMaxWidth(if (max == 0) 0f else (value.toFloat() / max).coerceIn(0f, 1f)).fillMaxHeight().background(colour))
    }
}

/** A named amount. The name is always there, so no bar has to be guessed. */
@Composable
fun Meter(label: String, value: Int, max: Int, colour: Color, modifier: Modifier = Modifier) {
    val c = LocalColours.current
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value of $max" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small),
    ) {
        Label(label, Modifier.widthIn(min = (50 * LocalDensity.current.fontScale).dp), Type.small, c.quiet, maxLines = 1)
        Bar(value, max, colour, Modifier.weight(1f))
        Label("$value/$max", Modifier.widthIn(min = (62 * LocalDensity.current.fontScale).dp), Type.small, align = TextAlign.End, maxLines = 1)
    }
}

/** A hairline between groups that space alone does not separate. */
@Composable
fun Divide(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(LocalColours.current.line))

/** The bar at the top of every screen but the first. */
@Composable
fun TopLine(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(end = Space.wide), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icon.BACK, "Back", onBack)
        Label(title, Modifier.weight(1f), Type.heading, maxLines = 1)
        end()
    }

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    align: TextAlign = TextAlign.Start,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: () -> Unit = {},
) {
    val c = LocalColours.current
    Column(modifier) {
        Label(label, style = Type.small, colour = c.quiet)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = style.copy(color = c.text, textAlign = align),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = keyboard,
            keyboardActions = KeyboardActions(onAny = { onDone() }),
            modifier = Modifier.padding(top = Space.tiny).fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(
                    Modifier.heightIn(min = Sizes.main).clip(Shapes.button).background(c.surface).border(1.5.dp, c.line, Shapes.button)
                        .padding(horizontal = Space.wide, vertical = Space.small),
                    contentAlignment = Alignment.CenterStart,
                ) { inner() }
            },
        )
    }
}
