package io.github.abecedapo.tabiji.desktop

import io.github.abecedapo.tabiji.game.Sound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundsTest {
    private fun ByteArray.numbers() = ShortArray(size / 2) { ((this[2 * it].toInt() and 0xFF) or (this[2 * it + 1].toInt() shl 8)).toShort() }

    @Test
    fun `every sound can be read, and two at once stay clear`() {
        val all = Sound.entries.associateWith { ComputerSounds.load(it) }
        all.forEach { (s, samples) -> assertTrue("$s", samples.size in 1_000..50_000 && samples.any { it > 3_000 }) }
        val block = ByteArray(1024)
        // Four of the loudest at once are bent, never cut off or turned around.
        val loud = all.getValue(Sound.CRITICAL)
        ComputerSounds.mix(List(4) { loud }, List(4) { 0 }, List(4) { 1f }, block)
        block.numbers().forEachIndexed { i, n -> assertTrue(n.toInt() == 0 || loud[i].toInt() == 0 || (n > 0) == (loud[i] > 0) || kotlin.math.abs(n.toInt()) < 8) }
        ComputerSounds.mix(listOf(loud), listOf(0), listOf(0f), block)
        assertTrue("volume 0 is silence", block.all { it.toInt() == 0 })
        ComputerSounds.mix(listOf(loud), listOf(loud.size), listOf(1f), block)
        assertEquals("after its end a sound is silent", 0, block.count { it.toInt() != 0 })
    }

    @Test
    fun `a computer without a speaker stays silent and keeps playing`() {
        val sounds = ComputerSounds()
        repeat(50) { Sound.entries.forEach { s -> sounds.play(s, 0.5f) } }
        Thread.sleep(300)
        sounds.play(Sound.WIN, 1f)
    }
}
