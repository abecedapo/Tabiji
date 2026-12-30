package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Grade(val value: Int) { AGAIN(1), HARD(2), GOOD(3), EASY(4) }

/** What is remembered about one topic. Days are counted from 1 January 1970. */
@Serializable(with = MemoryText::class)
data class Memory(
    /** Days until the chance to remember falls to 90 percent. */
    val stability: Double,
    /** 1 is easy, 10 is hard. */
    val difficulty: Double,
    val last: Long,
    val due: Long,
    val right: Int = 0,
    val wrong: Int = 0,
    /** Wrong the last time it was asked. */
    val shaky: Boolean = false,
)

/** How it was written up to version 1 of a study. */
@Serializable
private class OldMemory(val stability: Double, val difficulty: Double, val last: Long, val due: Long, val right: Int = 0, val wrong: Int = 0, val shaky: Boolean = false)

/** Seven numbers in one short text. A save holds more than a thousand of them, and with names for each number it grew too large for the server. */
internal object MemoryText : KSerializer<Memory> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Memory", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Memory) = encoder.encodeString(value.run { "$stability $difficulty $last $due $right $wrong ${if (shaky) 1 else 0}" })
    override fun deserialize(decoder: Decoder): Memory {
        val json = decoder as JsonDecoder
        val element = json.decodeJsonElement()
        if (element is JsonObject) return json.json.decodeFromJsonElement(OldMemory.serializer(), element).run { Memory(stability, difficulty, last, due, right, wrong, shaky) }
        val n = element.jsonPrimitive.content.split(' ')
        return Memory(n[0].toDouble(), n[1].toDouble(), n[2].toLong(), n[3].toLong(), n[4].toInt(), n[5].toInt(), n[6] == "1")
    }
}

/**
 * The open scheduling algorithm FSRS, version 6, with its published default values.
 * FsrsTest compares it with the reference implementation (py-fsrs, MIT license).
 */
object Fsrs {
    private val w = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
        1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
    )
    private val decay = -w[20]
    private val factor = 0.9.pow(1 / decay) - 1
    private const val RETENTION = 0.9
    private const val LONGEST = 36_500

    /** The chance that the topic is still remembered on [day]. */
    fun recall(memory: Memory, day: Long): Double = (1 + factor * max(0L, day - memory.last) / memory.stability).pow(decay)

    fun review(before: Memory?, grade: Grade, day: Long): Memory {
        val g = grade.value
        val stability: Double
        val difficulty: Double
        if (before == null) {
            stability = max(w[g - 1], LEAST)
            difficulty = firstDifficulty(g).coerceIn(1.0, 10.0)
        } else {
            stability = max(if (day <= before.last) sameDay(before.stability, g) else later(before, g, recall(before, day)), LEAST)
            difficulty = nextDifficulty(before.difficulty, g)
        }
        val right = grade != Grade.AGAIN
        return Memory(stability, difficulty, day, day + interval(stability), (before?.right ?: 0) + (if (right) 1 else 0), (before?.wrong ?: 0) + (if (right) 0 else 1), !right)
    }

    fun interval(stability: Double): Int = (stability / factor * (RETENTION.pow(1 / decay) - 1)).roundToInt().coerceIn(1, LONGEST)

    private fun firstDifficulty(g: Int) = w[4] - exp(w[5] * (g - 1)) + 1

    private fun nextDifficulty(d: Double, g: Int): Double {
        val moved = d + (10 - d) * -(w[6] * (g - 3)) / 9
        return (w[7] * firstDifficulty(4) + (1 - w[7]) * moved).coerceIn(1.0, 10.0)
    }

    private fun sameDay(s: Double, g: Int): Double {
        val gain = exp(w[17] * (g - 3 + w[18])) * s.pow(-w[19])
        return s * if (g >= 2) max(gain, 1.0) else gain
    }

    private fun later(m: Memory, g: Int, r: Double): Double {
        val s = m.stability
        if (g == 1) return min(w[11] * m.difficulty.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp((1 - r) * w[14]), s / exp(w[17] * w[18]))
        val hard = if (g == 2) w[15] else 1.0
        val easy = if (g == 4) w[16] else 1.0
        return s * (1 + exp(w[8]) * (11 - m.difficulty) * s.pow(-w[9]) * (exp((1 - r) * w[10]) - 1) * hard * easy)
    }

    private const val LEAST = 0.001
}
