package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** All icons share one construction: a 24 grid, a 2 wide round line, no filling. */
enum class Icon(internal val path: String) {
    ATTACK("M14 4H20V10L10 20M20 4L8 16M5 13L11 19M4 20L7 17"),
    BREAK("M12 3L20 6V12C20 17 16.500 20 12 21.500C7.500 20 4 17 4 12V6ZM13 3.500L10 9L14.500 12.500L10.500 16L12 21"),
    GUARD("M12 3L20 6V12C20 17 16.500 20 12 21.500C7.500 20 4 17 4 12V6Z"),
    POTION("M9 3H15M10 3V8.500L5.500 16C4 19 5.500 21 8 21H16C18.500 21 20 19 18.500 16L14 8.500V3M7 15H17"),
    LEFT("M20 12H4M10.500 5.500L4 12L10.500 18.500"),
    RIGHT("M4 12H20M13.500 5.500L20 12L13.500 18.500"),
    ABOVE("M12 20V4M5.500 10.500L12 4L18.500 10.500"),
    BACK("M15 5L8 12L15 19"),
    OPEN("M6 9L12 15L18 9"),
    CLOSE("M6 15L12 9L18 15"),
    NEXT("M9 5L16 12L9 19"),
    CHECK("M5 12.500L10 17.500L19 7"),
    CHOOSING("M4.500 12A0.500 0.500 0 1 0 5.500 12A0.500 0.500 0 1 0 4.500 12M11.500 12A0.500 0.500 0 1 0 12.500 12A0.500 0.500 0 1 0 11.500 12M18.500 12A0.500 0.500 0 1 0 19.500 12A0.500 0.500 0 1 0 18.500 12"),
    AWAY("M12 4A8 8 0 1 0 12 20A8 8 0 1 0 12 4M12 8V12.500L15 14.500"),
    EYE("M2.500 12C5.500 7 8.500 5.500 12 5.500C15.500 5.500 18.500 7 21.500 12C18.500 17 15.500 18.500 12 18.500C8.500 18.500 5.500 17 2.500 12ZM12 9.200A2.800 2.800 0 1 0 12 14.800A2.800 2.800 0 1 0 12 9.200"),
    TALK("M4 5H20V16H12L7 20.500V16H4Z"),
    HELP("M8.500 9C8.500 6.500 10 5 12.200 5C14.500 5 16 6.500 16 8.500C16 11 12.200 11.500 12.200 14.500M12.200 19V19.010"),
    CLAW("M6 4C9 9 9 15 6 20M12 4C15 9 15 15 12 20M18 4C21 9 21 15 18 20"),
    SWEEP("M3 8C9 3 17 5 20 13M20 13L21 6.500M20 13L14 11M4 14C7 12 11 12.500 14 16"),
    STONE("M4 19L6 10L12 5L18 9L20.500 19ZM9 11L12 13L16 11.500"),
    FALLEN("M6 6L18 18M18 6L6 18"),
    TWO("M8.500 11.500A3.500 3.500 0 1 0 8.500 4.500A3.500 3.500 0 1 0 8.500 11.500M2.500 20C2.500 16 5 14.500 8.500 14.500C12 14.500 14.500 16 14.500 20M16 11A3 3 0 1 0 16 5M17.500 14.500C20 15 21.500 16.500 21.500 19.500"),
    CARDS("M7 7H19V21H7ZM5 17V3H16"),
    WORLD("M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3M15.500 8.500L13.500 13.500L8.500 15.500L10.500 10.500Z"),
    JOURNAL("M5 4H17A2 2 0 0 1 19 6V20H7A2 2 0 0 1 5 18ZM5 18A2 2 0 0 1 7 16H19M9 8H15"),
    BAG("M6 9H18L20 20H4ZM9 9V7A3 3 0 0 1 15 7V9M4.800 14.500H19.200"),
    HERO("M12 4A3.800 3.800 0 1 0 12 11.600A3.800 3.800 0 1 0 12 4M4.500 20.500C4.500 16.500 7.500 14.500 12 14.500C16.500 14.500 19.500 16.500 19.500 20.500"),
    LEARN("M4 20C4 16.500 6 15.500 8.500 16.500C10 18 9 20 4 20ZM9.500 15L18.500 4L20.500 6L11 16.500"),
    CHART("M4 4H20V20H4ZM4 9.300H20M4 14.700H20M9.300 4V20M14.700 4V20"),
    AGAIN("M19 12A7 7 0 1 1 16.500 6.600M17 3V7H13"),
    BOAT("M3 13H21L18 19H6ZM11 13V4L18 10H11"),
    MAP("M3 6L9 4L15 6L21 4V18L15 20L9 18L3 20ZM9 4V18M15 6V20"),
    SEARCH("M10.500 4A6.500 6.500 0 1 0 10.500 17A6.500 6.500 0 1 0 10.500 4M15.500 15.500L20.500 20.500"),
    MORE("M4 7H13M17 7H20M4 17H7M11 17H20M15 5V9M9 15V19"),
    WALK("M12 3V21M12 5H19L21.500 8L19 11H12M12 12H5L2.500 15L5 18H12"),
    GIFT("M4 11H20V20H4ZM3 7.500H21V11H3ZM12 7.500V20M12 7.500C9 7.500 7.500 6.500 7.500 5C7.500 3.500 10.500 2.500 12 7.500C13.500 2.500 16.500 3.500 16.500 5C16.500 6.500 15 7.500 12 7.500"),
    COIN("M12 4A8 8 0 1 0 12 20A8 8 0 1 0 12 4M9.500 9.500H14.500V14.500H9.500Z"),
    STAR("M12 3.500L14.600 9L20.500 9.800L16.200 13.900L17.300 19.800L12 17L6.700 19.800L7.800 13.900L3.500 9.800L9.400 9Z"),
    FLAG("M6 21V4H18L15 8.500L18 13H6"),
    HEART("M12 20C5 15.500 3 12 3 8.800C3 6 5 4.500 7.300 4.500C9.500 4.500 11 5.800 12 7.500C13 5.800 14.500 4.500 16.700 4.500C19 4.500 21 6 21 8.800C21 12 19 15.500 12 20Z"),
    PLUS("M12 5V19M5 12H19"),
    MINUS("M5 12H19"),
    SAVE("M5 4H16L20 8V20H5ZM8 4V9H14V4M8 20V14H16V20"),
    DEVICE("M7 3H17V21H7ZM11 18H13"),
    LOCK("M6 11H18V20H6ZM8.500 11V8A3.500 3.500 0 0 1 15.500 8V11"),
    PICTURE("M4 5H20V19H4ZM4 16L9 11L13 15L16 12.500L20 16M15.500 8.500V8.510"),
}

@Composable
fun IconMark(icon: Icon, colour: Color, modifier: Modifier = Modifier, size: Dp = Sizes.icon, description: String? = null) {
    val say = if (description == null) Modifier.clearAndSetSemantics { } else Modifier.semantics { contentDescription = description }
    Spacer(
        modifier.size(size).then(say).drawWithCache {
            val path = PathParser().parsePathString(icon.path).toPath()
            val k = this.size.width / 24f
            val line = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind { scale(k, k, Offset.Zero) { drawPath(path, colour, style = line) } }
        },
    )
}
