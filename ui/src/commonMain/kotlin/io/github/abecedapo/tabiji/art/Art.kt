package io.github.abecedapo.tabiji.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.max

/*
 * The rules of every picture, enforced by tools/draw.py and drawn here:
 * one ink line of the same weight at any size, flat colour without shadows,
 * and distance as haze: a mix with the colour of the sky.
 */

/** A colour of the player's own, such as #3F8A5F, can stand wherever a material can. */
val OwnColour = Regex("#[0-9A-F]{6}")
fun ownColour(name: String): Color = Color(0xFF000000 or name.drop(1).toLong(16))
fun Color.asOwn(): String = "#%06X".format(toArgb() and 0xFFFFFF)

/** A thing that can be shown: its materials are names, so a variant only swaps names. */
class Drawing internal constructor(
    val id: String,
    val name: String,
    val kind: String,
    val width: Float,
    val height: Float,
    /** Where it stands, measured from the top. */
    val foot: Float,
    internal val turn: Float,
    internal val fit: List<Float>,
    internal val map: Map<String, String>,
    /** Where a hand holds it. */
    internal val grip: Offset?,
    read: () -> List<List<Part>>,
) {
    internal class Part(val slot: String, val path: Path, val line: Float?, val marks: List<Mark>, /** Lies on another drawing, and has no outline. */ val bare: Boolean = false)
    internal class Mark(val slot: String, val path: Path, val line: Float?, val free: Boolean)

    /** Paths are only built for pictures that are really shown. */
    internal val groups by lazy(read)
}

/** One flat shape or one drawing in a place, from far to near. */
internal sealed interface Layer {
    class Shape(val path: Path, val material: String, val tone: Int, val fog: Float, val soft: Float, val line: Boolean) : Layer
    class Piece(val id: String, val variant: String?, val x: Float, val y: Float, val scale: Float, val flip: Boolean, val fog: Float, val contact: Float) : Layer
}

class Place internal constructor(
    val id: String,
    val width: Float,
    val height: Float,
    internal val sky: Color,
    internal val ground: String,
    internal val stage: String,
    read: () -> List<Layer>,
) {
    internal val layers by lazy(read)
}

/** A person made of layers, from back to front. All layers share the frame of the people. */
data class Figure(val layers: List<Layered>)

/** One layer. [colours] replaces roles such as hair with materials. A [hold] puts a thing into a hand. */
data class Layered(val id: String, val colours: Map<String, String> = emptyMap(), val variant: String? = null, val hold: Hold? = null)

data class Hold(val x: Float, val y: Float, val angle: Float, val scale: Float, val flip: Boolean = false)

/** Someone who stands in a place. [x] and [y] are the feet, in the units of the place. A [figure] stands in for the drawing [id]. */
data class Actor(
    val id: String, val x: Float, val y: Float, val scale: Float, val variant: String? = null, val contact: Float = 0.5f,
    val lean: Float = 0f, val fog: Float = 0f, val flip: Boolean = false, val figure: Figure? = null,
)

class ArtLibrary private constructor(
    private val line: Float,
    private val ink: Color,
    private val materials: Map<String, List<Color>>,
    private val variants: Map<String, Map<String, Map<String, String>>>,
    private val drawings: Map<String, Drawing>,
    private val places: Map<String, Place>,
) {
    operator fun get(id: String): Drawing = drawings[id] ?: error("No drawing called $id")
    fun place(id: String): Place = places[id] ?: error("No place called $id")
    /** Everything that is a picture on its own, without the layers of a figure. */
    val all: List<Drawing> get() = drawings.values.filter { it.kind != "figure" }
    fun has(id: String): Boolean = id in drawings
    fun hasMaterial(name: String): Boolean = name in materials || OwnColour.matches(name)
    fun material(name: String): Color = tones(name)[0]

    /** The colour, its shade and its light. A colour that a player has mixed gets the other two by itself. */
    private fun tones(name: String): List<Color> = materials[name] ?: mixed.getOrPut(name) { ownColour(name).let { listOf(it, lerp(it, Color(0xFF14161F), 0.3f), lerp(it, Color.White, 0.3f)) } }
    private val mixed = ConcurrentHashMap<String, List<Color>>()
    val allPlaces: Collection<Place> get() = places.values
    fun variantsOf(id: String): List<String> = variants[id]?.keys?.toList().orEmpty()

    private fun colour(slot: String, map: Map<String, String>): Color {
        if (slot == "ink") return ink
        val name = slot.substringBefore('-')
        val tone = when (slot.substringAfter('-', "")) { "deep" -> 1; "pale" -> 2; else -> 0 }
        return tones(map[name] ?: name)[tone]
    }

    /**
     * Draws in the drawing's own units. [dp] is how many pixels one dp has,
     * [scale] how many pixels one unit has: together they keep the line the same on the screen.
     */
    internal fun DrawScope.paint(
        drawing: Drawing, variant: String?, scale: Float, dp: Float, haze: Color = Color.White, fog: Float = 0f,
        colours: Map<String, String> = emptyMap(), upright: Boolean = false,
    ) {
        val map = drawing.map + variants[drawing.id]?.get(variant).orEmpty() + colours
        val (dx, dy, k) = if (upright) Unmoved else drawing.fit
        val weight = line * dp / (scale * k)
        fun tint(slot: String) = colour(slot, map).let { if (fog == 0f) it else lerp(it, haze, fog) }
        val edge = if (fog == 0f) ink else lerp(ink, haze, fog)
        withTransform({
            translate(dx, dy)
            scale(k, k, Offset.Zero)
            if (!upright) rotate(drawing.turn, Offset(drawing.width / 2, drawing.height / 2))
        }) {
            for (group in drawing.groups) {
                for (p in group) {
                    if (p.bare) continue
                    if (p.line == null) drawPath(p.path, edge)
                    drawPath(p.path, edge, style = round(2 * weight + (p.line ?: 0f)))
                }
                for (p in group) if (p.line == null) drawPath(p.path, tint(p.slot)) else drawPath(p.path, tint(p.slot), style = round(if (p.line == 0f) weight else p.line))
                for (p in group) for (m in p.marks) {
                    val draw: DrawScope.() -> Unit = {
                        if (m.line == null) drawPath(m.path, tint(m.slot)) else drawPath(m.path, tint(m.slot), style = round(if (m.line == 0f) weight else m.line))
                    }
                    if (m.free || p.line != null) draw() else clipPath(p.path) { draw() }
                }
            }
        }
    }

    /** Draws every layer of a person. Things in a hand turn around their grip. */
    internal fun DrawScope.paint(figure: Figure, scale: Float, dp: Float, haze: Color = Color.White, fog: Float = 0f) {
        for (layer in figure.layers) {
            val drawing = this@ArtLibrary[layer.id]
            val hold = layer.hold
            if (hold == null) paint(drawing, layer.variant, scale, dp, haze, fog, layer.colours)
            else {
                val grip = drawing.grip ?: Offset(drawing.width / 2, drawing.height / 2)
                withTransform({
                    translate(hold.x, hold.y)
                    rotate(hold.angle, Offset.Zero)
                    scale(if (hold.flip) -hold.scale else hold.scale, hold.scale, Offset.Zero)
                    translate(-grip.x, -grip.y)
                }) { paint(drawing, layer.variant, scale * hold.scale, dp, haze, fog, layer.colours, upright = true) }
            }
        }
    }

    /** Draws a place so that [left], [top] is the upper left corner. One unit is [scale] pixels. */
    internal fun DrawScope.paint(place: Place, actors: List<Actor>, left: Float, top: Float, scale: Float, dp: Float) {
        drawRect(place.sky)
        val weight = line * dp / scale
        withTransform({
            scale(scale, scale, Offset.Zero)
            translate(-left, -top)
        }) {
            for (layer in place.layers) when (layer) {
                is Layer.Shape -> {
                    drawPath(layer.path, lerp(materials.getValue(layer.material)[layer.tone], place.sky, layer.fog))
                    if (layer.line) drawPath(layer.path, lerp(ink, place.sky, max(layer.fog, layer.soft)), style = round(weight))
                }
                is Layer.Piece -> stand(place, place.ground, layer.id, null, layer.variant, layer.x, layer.y, layer.scale, layer.flip, layer.fog, layer.contact, 0f, scale, dp)
            }
            for (a in actors) stand(place, place.stage, a.id, a.figure, a.variant, a.x, a.y, a.scale, a.flip, a.fog, a.contact, a.lean, scale, dp)
        }
    }

    private fun DrawScope.stand(
        place: Place, surface: String, id: String, figure: Figure?, variant: String?, x: Float, y: Float, k: Float,
        flip: Boolean, fog: Float, contact: Float, lean: Float, scale: Float, dp: Float,
    ) {
        val drawing = this@ArtLibrary[if (figure == null) id else BODY]
        if (contact > 0f) {
            val w = drawing.width * k * contact
            val h = w / 8 + 4
            drawOval(lerp(materials.getValue(surface)[1], place.sky, fog), Offset(x + (if (flip) -lean else lean) - w / 2, y - h / 2), Size(w, h))
        }
        withTransform({
            translate(x - drawing.width * k / 2, y - drawing.foot * k)
            if (flip) scale(-1f, 1f, Offset(drawing.width * k / 2, 0f))
            scale(k, k, Offset.Zero)
        }) { if (figure == null) paint(drawing, variant, k * scale, dp, place.sky, fog) else paint(figure, k * scale, dp, place.sky, fog) }
    }

    private fun round(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

    companion object {
        /** The frame of every person. */
        const val BODY = "head"
        private val Unmoved = listOf(0f, 0f, 1f)

        /** Reads the file that tools/draw.py exports. */
        fun parse(text: String): ArtLibrary {
            val pack = Json.parseToJsonElement(text).jsonObject
            return ArtLibrary(
                line = pack.number("line"),
                ink = colour(pack.word("ink")),
                materials = pack.getValue("materials").jsonObject.mapValues { m -> m.value.jsonArray.map { colour(it.jsonPrimitive.content) } },
                variants = pack.getValue("variants").jsonObject.mapValues { d -> d.value.jsonObject.mapValues { v -> v.value.words() } },
                drawings = pack.getValue("drawings").jsonArray.map { drawing(it.jsonObject) }.associateBy { it.id },
                places = pack.getValue("scenes").jsonObject.map { (id, s) -> place(id, s.jsonObject) }.associateBy { it.id },
            )
        }

        private fun JsonObject.number(key: String, other: Float? = null) = get(key)?.jsonPrimitive?.float ?: other ?: error("$key is missing")
        private fun JsonObject.word(key: String) = getValue(key).jsonPrimitive.content
        private fun JsonObject.flag(key: String, other: Boolean = false) = get(key)?.jsonPrimitive?.boolean ?: other
        private fun kotlinx.serialization.json.JsonElement.words() = jsonObject.mapValues { it.value.jsonPrimitive.content }
        private fun colour(hex: String) = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
        private fun path(d: String) = PathParser().parsePathString(d).toPath()

        private fun drawing(json: JsonObject) = Drawing(
            id = json.word("id"), name = json.word("name"), kind = json.word("kind"),
            width = json.number("w"), height = json.number("h"), foot = json.number("foot"), turn = json.number("turn"),
            fit = json.getValue("fit").jsonArray.map { it.jsonPrimitive.float }, map = json.getValue("map").words(),
            grip = json["grip"]?.jsonArray?.let { (x, y) -> Offset(x.jsonPrimitive.float, y.jsonPrimitive.float) },
        ) {
            json.getValue("groups").jsonArray.map { group ->
                group.jsonArray.map { it.jsonObject }.map { p ->
                    Drawing.Part(p.word("c"), path(p.word("d")), p["w"]?.jsonPrimitive?.float, (p["m"] ?: JsonArray(emptyList())).jsonArray.map { it.jsonObject }.map { m ->
                        Drawing.Mark(m.word("c"), path(m.word("d")), m["w"]?.jsonPrimitive?.float, m.flag("free"))
                    }, p.flag("bare"))
                }
            }
        }

        private fun place(id: String, json: JsonObject) = Place(id, json.number("w"), json.number("h"), colour(json.word("sky")), json.word("ground"), json.word("stage")) {
            json.getValue("layers").jsonArray.map { it.jsonObject }.map { l ->
                if ("d" in l) {
                    Layer.Shape(path(l.word("d")), l.word("c"), l["tone"]?.jsonPrimitive?.int ?: 0, l.number("fog", 0f), l.number("soft", 0f), l.flag("line", true))
                } else {
                    Layer.Piece(l.word("id"), l["v"]?.jsonPrimitive?.contentOrNull, l.number("x"), l.number("y"), l.number("k", 1f), l.flag("flip"), l.number("fog", 0f), l.number("contact", 0f))
                }
            }
        }
    }
}
