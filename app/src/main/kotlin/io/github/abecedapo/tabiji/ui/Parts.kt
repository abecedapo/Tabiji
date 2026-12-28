package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val Corner = RoundedCornerShape(10.dp)

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    colour: Color = LocalColours.current.text,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, style.copy(color = colour, textAlign = align), maxLines = maxLines)

enum class Emphasis { STRONG, NORMAL }

@Composable
fun Action(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: Emphasis = Emphasis.NORMAL,
    enabled: Boolean = true,
    note: String? = null,
) {
    val c = LocalColours.current
    val strong = emphasis == Emphasis.STRONG
    val ink = when {
        !enabled -> c.quiet
        strong -> c.onPrimary
        else -> c.text
    }
    Column(
        modifier
            .heightIn(min = 52.dp)
            .clip(Corner)
            .background(if (strong && enabled) c.primary else c.surface)
            .border(1.dp, if (strong && enabled) c.primary else c.line, Corner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Label(text, style = Type.strong, colour = ink, align = TextAlign.Center)
        if (note != null) Label(note, style = Type.small, colour = if (strong && enabled) c.onPrimary else c.quiet, align = TextAlign.Center)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalColours.current
    Column(
        modifier.fillMaxWidth().clip(Corner).background(c.surface).border(1.dp, c.line, Corner).padding(16.dp),
        content = content,
    )
}

@Composable
fun Meter(label: String, value: Int, max: Int, colour: Color, modifier: Modifier = Modifier) {
    val c = LocalColours.current
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value of $max" }) {
        Row(Modifier.fillMaxWidth()) {
            Label(label, Modifier.weight(1f), Type.small, c.quiet, maxLines = 1)
            Label("$value / $max", style = Type.small, colour = c.text)
        }
        Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.line)) {
            Box(Modifier.fillMaxWidth(if (max == 0) 0f else value.toFloat() / max).fillMaxHeight().background(colour))
        }
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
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
            textStyle = style.copy(color = c.text),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = keyboard,
            keyboardActions = KeyboardActions(onAny = { onDone() }),
            modifier = Modifier.padding(top = 4.dp).fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(
                    Modifier.heightIn(min = 52.dp).clip(Corner).background(c.surface).border(1.dp, c.line, Corner)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { inner() }
            },
        )
    }
}
