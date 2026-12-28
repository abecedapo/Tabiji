package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.unit.sp

@Immutable
data class Colours(
    val background: Color,
    val surface: Color,
    val line: Color,
    val text: Color,
    val quiet: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val positive: Color,
    val warning: Color,
    val error: Color,
)

val LightColours = Colours(
    background = Color(0xFFF3F5F8), surface = Color(0xFFFFFFFF), line = Color(0xFFD3DAE3),
    text = Color(0xFF16233A), quiet = Color(0xFF55697D),
    primary = Color(0xFF2B4C7E), onPrimary = Color(0xFFFFFFFF), accent = Color(0xFFB5451F),
    positive = Color(0xFF2A7354), warning = Color(0xFF8A5C00), error = Color(0xFFB3261E),
)

val DarkColours = Colours(
    background = Color(0xFF121A26), surface = Color(0xFF1B2636), line = Color(0xFF33425A),
    text = Color(0xFFE6EBF1), quiet = Color(0xFF9FB0C0),
    primary = Color(0xFF8FB3E6), onPrimary = Color(0xFF121A26), accent = Color(0xFFF08A5D),
    positive = Color(0xFF6CC49A), warning = Color(0xFFE0B04A), error = Color(0xFFF2877E),
)

/** One family for Latin and Japanese, so no character falls back to another font. */
class Typography(family: FontFamily) {
    private val base = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 24.sp)
    val body = base
    val strong = base.copy(fontWeight = FontWeight.Bold)
    val small = base.copy(fontSize = 14.sp, lineHeight = 20.sp)
    val heading = base.copy(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    val title = base.copy(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
    val code = base.copy(fontSize = 40.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
    private val japanese = base.copy(localeList = LocaleList("ja"))
    val japaneseBody = japanese.copy(fontSize = 20.sp, lineHeight = 28.sp)
    val japaneseLarge = japanese.copy(fontSize = 52.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold)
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
