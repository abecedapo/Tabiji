package io.github.abecedapo.tabiji.art

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.min

/** A drawing made of layers that name a colour slot. The colours come from a palette at run time. */
class LayeredArt(
    val id: String,
    val width: Float,
    val height: Float,
    private val outline: Float,
    private val gap: Float,
    private val layers: List<Layer>,
    val palettes: Map<String, Map<String, Color>>,
) {
    class Layer(
        val slot: String,
        val path: Path,
        val part: Boolean,
        val flat: Boolean,
        val clip: Path?,
        val gap: Boolean,
        val line: Float?,
        /** Everything this part may cover. A thin gap appears where it does. */
        val below: Path?,
    )

    /** Must stay in step with svg() in tools/art.py, which draws the review sheets. */
    fun DrawScope.paint(palette: String) {
        val colours = palettes[palette] ?: palettes.values.first()
        val ink = colours.getValue("ink")
        val resist = colours.getValue("gap")
        val first = layers.indexOfFirst { it.part && !it.flat }
        layers.forEachIndexed { index, layer ->
            if (index == first) layers.filter { it.part && !it.flat }.forEach { part ->
                if (part.line == null) drawPath(part.path, ink)
                drawPath(part.path, ink, style = round(2 * outline + (part.line ?: 0f)))
            }
            if (layer.below != null) clipPath(layer.below) {
                drawPath(layer.path, resist, style = round(2 * gap + (layer.line ?: 0f)))
            }
            val colour = colours.getValue(layer.slot)
            val body: DrawScope.() -> Unit = {
                if (layer.gap) drawPath(layer.path, resist, style = round(2 * gap))
                if (layer.line != null) drawPath(layer.path, colour, style = round(layer.line)) else drawPath(layer.path, colour)
            }
            if (layer.clip != null) clipPath(layer.clip) { body() } else body()
        }
    }

    private fun round(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
}

class ArtLibrary private constructor(private val art: Map<String, LayeredArt>) {
    operator fun get(id: String): LayeredArt = art[id] ?: error("No drawing called $id")

    companion object {
        fun load(context: Context): ArtLibrary {
            val text = context.assets.open("art.json").use { it.readBytes().decodeToString() }
            val list = JSONArray(text)
            return ArtLibrary(List(list.length()) { read(list.getJSONObject(it)) }.associateBy { it.id })
        }

        private fun read(json: JSONObject): LayeredArt {
            val rows = json.getJSONArray("layers").let { a -> List(a.length()) { a.getJSONObject(it) } }
            val paths = rows.map { PathParser().parsePathString(it.getString("d")).toPath() }
            var covered: Path? = null
            val layers = rows.mapIndexed { i, row ->
                val part = row.getBoolean("part")
                val flat = row.optBoolean("flat")
                val line = if (row.has("line")) row.getDouble("line").toFloat() else null
                val layer = LayeredArt.Layer(
                    slot = row.getString("slot"),
                    path = paths[i],
                    part = part,
                    flat = flat,
                    clip = if (row.has("clip")) paths[row.getInt("clip")] else null,
                    gap = row.optBoolean("gap"),
                    line = line,
                    below = if (part && !flat) covered else null,
                )
                if (part && !flat && line == null) {
                    covered = covered?.let { Path.combine(PathOperation.Union, it, paths[i]) } ?: paths[i]
                }
                layer
            }
            val palettes = json.getJSONObject("palettes").let { all ->
                all.keys().asSequence().associateWith { name ->
                    val slots = all.getJSONObject(name)
                    slots.keys().asSequence().associateWith { Color(android.graphics.Color.parseColor(slots.getString(it))) }
                }
            }
            return LayeredArt(
                id = json.getString("id"),
                width = json.getDouble("w").toFloat(),
                height = json.getDouble("h").toFloat(),
                outline = json.getDouble("outline").toFloat(),
                gap = json.getDouble("gap").toFloat(),
                layers = layers,
                palettes = palettes,
            )
        }
    }
}

val LocalArt = compositionLocalOf<ArtLibrary> { error("ArtLibrary is missing") }

/** Draws the picture once at the size it is shown, then reuses the bitmap. */
@Composable
fun Picture(id: String, palette: String, description: String?, modifier: Modifier = Modifier) {
    val art = LocalArt.current[id]
    val label = if (description == null) Modifier.clearAndSetSemantics { } else Modifier.semantics {
        contentDescription = description
        role = Role.Image
    }
    Spacer(
        modifier.then(label).drawWithCache {
            val factor = min(size.width / art.width, size.height / art.height)
            val w = ceil(art.width * factor).toInt().coerceAtLeast(1)
            val h = ceil(art.height * factor).toInt().coerceAtLeast(1)
            val bitmap = ImageBitmap(w, h)
            CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bitmap), Size(w.toFloat(), h.toFloat())) {
                scale(factor, pivot = androidx.compose.ui.geometry.Offset.Zero) { with(art) { paint(palette) } }
            }
            onDrawBehind {
                drawImage(bitmap, androidx.compose.ui.geometry.Offset((size.width - w) / 2, (size.height - h) / 2))
            }
        },
    )
}
