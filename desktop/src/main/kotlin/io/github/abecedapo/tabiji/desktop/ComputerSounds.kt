package io.github.abecedapo.tabiji.desktop

import io.github.abecedapo.tabiji.game.Sound
import io.github.abecedapo.tabiji.game.Sounds
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.concurrent.thread

/**
 * Plays the sounds of the game on a computer. One thread adds up everything that is heard at the moment and gives it to
 * the speaker. After a few silent seconds it lets go of the speaker again.
 */
class ComputerSounds : Sounds {
    private class Voice(val samples: ShortArray, val volume: Float) { var at = 0 }

    private val waiting = LinkedBlockingQueue<Voice>()
    private val samples: Map<Sound, ShortArray> by lazy { Sound.entries.associateWith(::load) }
    @Volatile private var broken = false

    init { thread(isDaemon = true, name = "sounds") { run() } }

    override fun play(sound: Sound, volume: Float) {
        // Whatever is late is not worth hearing any more.
        if (!broken && waiting.size < MOST) waiting.offer(Voice(samples.getValue(sound), volume))
    }

    private fun run() {
        while (true) {
            val first = waiting.take()
            // A computer without a speaker, or one that is in use by something else, stays silent.
            runCatching { speak(first) }.onFailure { if (it is IllegalArgumentException) broken = true; waiting.clear() }
            if (broken) return
        }
    }

    private fun speak(first: Voice) {
        val line = AudioSystem.getSourceDataLine(FORMAT)
        line.open(FORMAT, BLOCK * 2 * 4)
        try {
            line.start()
            val voices = mutableListOf(first)
            val bytes = ByteArray(BLOCK * 2)
            while (true) {
                waiting.drainTo(voices)
                if (voices.isEmpty()) {
                    line.drain()
                    voices += waiting.poll(QUIET, TimeUnit.SECONDS) ?: return
                }
                mix(voices.map { it.samples }, voices.map { it.at }, voices.map { it.volume }, bytes)
                voices.forEach { it.at += BLOCK }
                voices.removeAll { it.at >= it.samples.size }
                line.write(bytes, 0, bytes.size)
            }
        } finally { line.close() }
    }

    companion object {
        private const val RATE = 22_050f
        private const val BLOCK = 512
        private const val MOST = 8
        private const val QUIET = 4L
        private val FORMAT = AudioFormat(RATE, 16, 1, true, false)

        /** The numbers of one file, without what stands before them. */
        internal fun load(sound: Sound): ShortArray = AudioSystem.getAudioInputStream(resource("sounds/${sound.file}").inputStream()).use { s ->
            require(s.format.sampleRate == RATE && s.format.channels == 1 && s.format.sampleSizeInBits == 16 && !s.format.isBigEndian) { "${sound.file} has another format" }
            val b = s.readAllBytes()
            ShortArray(b.size / 2) { i -> ((b[2 * i].toInt() and 0xFF) or (b[2 * i + 1].toInt() shl 8)).toShort() }
        }

        /** Adds up a block of every voice. Too much of it is bent back gently instead of being cut off. */
        internal fun mix(voices: List<ShortArray>, at: List<Int>, volume: List<Float>, into: ByteArray) {
            for (i in 0 until into.size / 2) {
                var sum = 0f
                for (v in voices.indices) sum += (voices[v].getOrNull(at[v] + i) ?: 0) / 32768f * volume[v]
                val s = (kotlin.math.tanh(sum) * 32767).toInt()
                into[2 * i] = s.toByte()
                into[2 * i + 1] = (s shr 8).toByte()
            }
        }
    }
}
