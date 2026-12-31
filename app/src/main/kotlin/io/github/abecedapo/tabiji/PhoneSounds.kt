package io.github.abecedapo.tabiji

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import io.github.abecedapo.tabiji.game.Sound
import io.github.abecedapo.tabiji.game.Sounds

/** Plays the sounds of the game on a phone, as loud as games and music are there. */
class PhoneSounds(context: Context) : Sounds {
    private val pool = SoundPool.Builder().setMaxStreams(4)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids = Sound.entries.associateWith { s -> context.assets.openFd("sounds/${s.file}").use { pool.load(it, 1) } }

    override fun play(sound: Sound, volume: Float) { pool.play(ids.getValue(sound), volume, volume, 1, 0, 1f) }
}
