package io.github.abecedapo.tabiji.art

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.ceil
import kotlin.math.min

val LocalArt = compositionLocalOf<ArtLibrary> { error("ArtLibrary is missing") }

private fun Modifier.describe(text: String?) =
    if (text == null) clearAndSetSemantics { } else semantics { contentDescription = text; role = Role.Image }

/** Paints once at the size on the screen, then reuses the bitmap. */
private fun CacheDrawScope.once(filter: ColorFilter? = null, paint: DrawScope.() -> Unit): DrawResult {
    val w = ceil(size.width).toInt().coerceAtLeast(1)
    val h = ceil(size.height).toInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(w, h)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), Size(w.toFloat(), h.toFloat()), paint)
    return onDrawBehind { drawImage(bitmap, colorFilter = filter) }
}

/** One drawing, as large as fits. A [head] shows only the upper part, for a small portrait. */
@Composable
fun Picture(id: String, description: String?, modifier: Modifier = Modifier, variant: String? = null, head: Boolean = false) {
    val library = LocalArt.current
    val drawing = library[id]
    // Remembered, so that a screen that changes every second does not paint its pictures again.
    val paint: CacheDrawScope.() -> DrawResult = remember(library, id, variant, head) {
        {
            once {
                val k = if (head) size.width / HEAD else min(size.width / drawing.width, size.height / drawing.height)
                val left = if (head) (HEAD_X - HEAD / 2) * k else (drawing.width * k - size.width) / 2
                val top = if (head) 0f else (drawing.height * k - size.height) / 2
                withTransform({ translate(-left, -top); scale(k, k, Offset.Zero) }) { with(library) { paint(drawing, variant, k, density) } }
            }
        }
    }
    Spacer(modifier.describe(description).clipToBounds().drawWithCache(paint))
}

/** A person made of layers, whole or only the head. */
@Composable
fun FigurePicture(figure: Figure, description: String?, modifier: Modifier = Modifier, head: Boolean = false, flip: Boolean = false) {
    val library = LocalArt.current
    val paint: CacheDrawScope.() -> DrawResult = remember(library, figure, head, flip) {
        {
            once {
                val k = if (head) size.width / HEAD else min(size.width / FRAME, size.height / FRAME)
                val left = if (head) (HEAD_X - HEAD / 2) * k else (FRAME * k - size.width) / 2
                val top = if (head) 0f else (FRAME * k - size.height) / 2
                withTransform({
                    if (flip) scale(-1f, 1f)
                    translate(-left, -top)
                    scale(k, k, Offset.Zero)
                }) { with(library) { paint(figure, k, density) } }
            }
        }
    }
    Spacer(modifier.describe(description).clipToBounds().drawWithCache(paint))
}

private const val FRAME = 128f

/** Where the head is in the drawings of people, and how much around it a portrait shows. */
private const val HEAD_X = 54f
private const val HEAD = 60f

/** How a place meets the screen: turns its units into dp. */
data class PlaceView internal constructor(val left: Float, val top: Float, val scale: Float, val visible: Float) {
    /** The middle of what can be seen. */
    val centre: Float get() = left + visible / 2
    fun x(units: Float): Dp = Dp((units - left) * scale)
    fun y(units: Float): Dp = Dp((units - top) * scale)
}

/**
 * A place, cropped to the space it gets. The lower part always stays, [top] units of sky may go.
 * In the dark theme the same picture is only dimmed, it does not become another style.
 */
@Composable
fun PlacePicture(
    id: String,
    description: String?,
    modifier: Modifier = Modifier,
    top: Float = 0f,
    middle: Float? = null,
    dim: Boolean = false,
    /** The light of the hour. */
    light: Light = Light.DAY,
    actors: (PlaceView) -> List<Actor> = { emptyList() },
    over: @Composable BoxScope.(PlaceView) -> Unit = {},
) {
    val library = LocalArt.current
    val place = library.place(id)
    BoxWithConstraints(modifier.clipToBounds()) {
        val view = place(place, maxWidth.value, maxHeight.value, top, middle)
        val cast = actors(view)
        val paint: CacheDrawScope.() -> DrawResult = remember(library, id, view, cast, dim, light) {
            { once(filter(light, dim)) { with(library) { paint(place, cast, view.left, view.top, view.scale * density, density) } } }
        }
        Spacer(Modifier.fillMaxSize().describe(description).drawWithCache(paint))
        over(view)
    }
}

private fun place(place: Place, w: Float, h: Float, top: Float, middle: Float?): PlaceView {
    // As tall as the space allows, but never narrower than it.
    val scale = maxOf(h / (place.height - top), w / place.width)
    val visible = w / scale
    val left = ((middle ?: (place.width / 2)) - visible / 2).coerceIn(0f, place.width - visible)
    return PlaceView(left, place.height - h / scale, scale, visible)
}

/** How the hour colours a place: the drawing stays the same, only its light changes. */
enum class Light(internal val red: Float, internal val green: Float, internal val blue: Float) {
    MORNING(1f, 0.97f, 0.93f), DAY(1f, 1f, 1f), EVENING(0.98f, 0.86f, 0.76f), NIGHT(0.56f, 0.62f, 0.80f)
}

private fun filter(light: Light, dim: Boolean): ColorFilter? {
    if (light == Light.DAY && !dim) return null
    // The dark theme only dims. At night the picture is dark enough already.
    val (r, g, b) = if (dim && light != Light.NIGHT) Triple(0.74f, 0.77f, 0.86f) else Triple(1f, 1f, 1f)
    return ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(light.red * r, light.green * g, light.blue * b, 1f) })
}
