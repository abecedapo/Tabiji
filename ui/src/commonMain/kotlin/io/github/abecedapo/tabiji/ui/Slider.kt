package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** An amount from 0 to [most], given as a part of 1. It can be dragged, tapped, and moved with the arrow keys. */
@Composable
fun Slider(name: String, value: Float, most: Int, from: Color, to: Color, onChange: (Float) -> Unit) {
    val c = LocalColours.current
    val now = (value * most).roundToInt()
    val change by rememberUpdatedState(onChange)
    val at by rememberUpdatedState(now)
    fun step(by: Int) = change((at + by).coerceIn(0, most) / most.toFloat())
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Label(name, Modifier.width(48.dp), Type.small)
        BoxWithConstraints(
            Modifier.weight(1f).height(40.dp)
                .semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(now.toFloat(), 0f..most.toFloat()); setProgress { change((it / most).coerceIn(0f, 1f)); true } }
                .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.DirectionLeft -> { step(-5); true }; Key.DirectionRight -> { step(5); true }; else -> false } }
                .focusable()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var touch = awaitFirstDown()
                        while (true) {
                            touch.consume()
                            change((touch.position.x / size.width).coerceIn(0f, 1f))
                            touch = awaitPointerEvent().changes.firstOrNull { it.id == touch.id && it.pressed } ?: break
                        }
                    }
                },
            Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(16.dp).clip(Shapes.bar).background(Brush.horizontalGradient(listOf(from, to))).border(1.dp, c.line, Shapes.bar))
            Box(Modifier.offset(x = (maxWidth - 14.dp) * value).width(14.dp).height(32.dp).clip(Shapes.bar).background(c.surface).border(2.5.dp, c.text, Shapes.bar))
        }
        Label("$now", Modifier.width(32.dp), Type.small, align = TextAlign.End)
    }
}
