package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Every size, colour and letter of the interface is named here. Screens use these names only.
 * The text has the colour of the ink line in the pictures, so words and drawings belong together.
 */

@Immutable
data class Colours(
    val dark: Boolean,
    val background: Color,
    /** Something that can be pressed or typed into. */
    val surface: Color,
    /** The mid-tone behind small pictures. The ink line stays visible on it in both themes. */
    val field: Color,
    val line: Color,
    val text: Color,
    val quiet: Color,
    val primary: Color,
    val onPrimary: Color,
    /** Japanese words, and what is rare or special. */
    val special: Color,
    val party: Color,
    val enemy: Color,
    val stance: Color,
    val warning: Color,
    /** The same as a small mark on a filled field. */
    val warningMark: Color,
    val error: Color,
    /** Lies over the page while a sheet is open. */
    val veil: Color,
)

val LightColours = Colours(
    dark = false,
    background = Color(0xFFF3F4EE), surface = Color(0xFFFFFFFF), field = Color(0xFFDDE3D6), line = Color(0xFFD3D8CB),
    text = Color(0xFF2B2E3B), quiet = Color(0xFF5C6170),
    primary = Color(0xFF356B55), onPrimary = Color(0xFFFFFFFF), special = Color(0xFF94570F),
    party = Color(0xFF3F8A5F), enemy = Color(0xFFB4463E), stance = Color(0xFF4F74A8),
    warning = Color(0xFF94570F), warningMark = Color(0xFFF2C14E), error = Color(0xFFA83A34), veil = Color(0x8C1C1F29),
)

val DarkColours = Colours(
    dark = true,
    background = Color(0xFF1C1F29), surface = Color(0xFF282C38), field = Color(0xFF4A525C), line = Color(0xFF3C4250),
    text = Color(0xFFEEF0E9), quiet = Color(0xFFABB1BD),
    primary = Color(0xFF8CC3A4), onPrimary = Color(0xFF1C1F29), special = Color(0xFFE9B85C),
    party = Color(0xFF7CC096), enemy = Color(0xFFE2796E), stance = Color(0xFF8FAEDB),
    warning = Color(0xFFE9B85C), warningMark = Color(0xFF94570F), error = Color(0xFFF08C82), veil = Color(0xB30E1016),
)

object Space {
    val tiny = 4.dp
    val small = 8.dp
    val normal = 12.dp
    val wide = 16.dp
    /** Between a page and the edge of the screen. */
    val page = 20.dp
    val section = 24.dp
}

object Shapes {
    val button = RoundedCornerShape(14.dp)
    val field = RoundedCornerShape(10.dp)
    val bar = RoundedCornerShape(4.dp)
}

object Sizes {
    val main = 56.dp
    val other = 48.dp
    val icon = 24.dp
    val smallIcon = 18.dp
    val bar = 8.dp
}

/** The paint on the stones of the old mine. Rock looks the same in both themes, and every stone also says its colour. */
object Paint {
    val stone = Color(0xFFBDB9AC)
    val ink = Color(0xFF2B2E3B)
    val grey = Color(0xFF8B8A84)
    val red = Color(0xFFC4524A)
    val blue = Color(0xFF4F7FC0)
    val white = Color(0xFFF7F5EC)
    val black = Color(0xFF4A4C57)
    /** A bed in the garden. */
    val earth = Color(0xFF614933)

    fun of(name: String) = when (name) { "red" -> red; "blue" -> blue; "white" -> white; "black" -> black; else -> grey }
}

/** One family, two weights. It holds Latin, Slovenian and Japanese letters of the same roundness as the drawings. */
class Typography(family: FontFamily) {
    private val base = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
    private val heavy = FontWeight.ExtraBold
    val body = base
    val strong = base.copy(fontWeight = heavy)
    val small = base.copy(fontSize = 14.sp, lineHeight = 19.sp)
    val smallStrong = small.copy(fontWeight = heavy)
    val heading = base.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = heavy)
    val title = base.copy(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = heavy)
    val code = base.copy(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = heavy, letterSpacing = 5.sp)
    val damage = base.copy(fontSize = 26.sp, lineHeight = 28.sp, fontWeight = heavy)
    private val japanese = base.copy(localeList = LocaleList("ja"))
    val word = japanese.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = heavy)
    /** One sign alone on a page. */
    val sign = japanese.copy(fontSize = 104.sp, lineHeight = 120.sp, fontWeight = heavy)
    /** Words to choose from, where reading them is the task. */
    val board = japanese.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = heavy)
    val bigWord = japanese.copy(fontSize = 42.sp, lineHeight = 52.sp, fontWeight = heavy)
}

val LocalColours = staticCompositionLocalOf { LightColours }
val LocalType = staticCompositionLocalOf<Typography> { error("Typography is missing") }

val Type: Typography
    @Composable @ReadOnlyComposable get() = LocalType.current

@Composable
fun TabijiTheme(font: FontFamily, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val type = remember(font) { Typography(font) }
    CompositionLocalProvider(LocalColours provides if (dark) DarkColours else LightColours, LocalType provides type, content = content)
}
