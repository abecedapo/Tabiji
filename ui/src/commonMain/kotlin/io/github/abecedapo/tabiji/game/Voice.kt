package io.github.abecedapo.tabiji.game

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class VoiceState { LOOKING, READY, MISSING }

/** Reads Japanese aloud with a voice of the device. Nothing is recorded, and nothing leaves the device. */
interface Voice {
    val state: StateFlow<VoiceState>

    /** What to do on a device that has no Japanese voice. */
    val howToAdd: String

    fun say(kana: String, slow: Boolean = false)
    fun stop()
}

/** For devices and tests without a voice. The game leaves out what needs one. */
object NoVoice : Voice {
    override val state: StateFlow<VoiceState> = MutableStateFlow(VoiceState.MISSING)
    override val howToAdd = "This device has no Japanese voice."
    override fun say(kana: String, slow: Boolean) = Unit
    override fun stop() = Unit
}

/** Spaces only help the eye. A voice would stop at each of them. */
fun spoken(kana: String): String = kana.replace(" ", "").replace("＿", "")
