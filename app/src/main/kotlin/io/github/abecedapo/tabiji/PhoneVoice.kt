package io.github.abecedapo.tabiji

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import io.github.abecedapo.tabiji.game.Voice
import io.github.abecedapo.tabiji.game.VoiceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** The voice that Android brings along. Only voices that work without the internet are used. */
class PhoneVoice(private val context: Context) : Voice {
    private val mutable = MutableStateFlow(VoiceState.LOOKING)
    override val state: StateFlow<VoiceState> = mutable
    override val howToAdd = "This phone has no Japanese voice yet. Search the settings of your phone for text to speech and install Japanese there. After that you can train your ears here."
    private val main = Handler(Looper.getMainLooper())
    private var speech: TextToSpeech? = null

    /** Asks again as long as nothing was found, because a voice can be installed at any time. */
    fun look() {
        if (mutable.value == VoiceState.READY) return
        speech?.shutdown()
        // The answer can come before the constructor has returned.
        speech = TextToSpeech(context.applicationContext) { status -> main.post { settle(status) } }
    }

    private fun settle(status: Int) {
        val talks = speech
        mutable.value = if (status == TextToSpeech.SUCCESS && talks != null && runCatching { choose(talks) }.getOrDefault(false)) VoiceState.READY else VoiceState.MISSING
    }

    private fun choose(talks: TextToSpeech): Boolean {
        if (talks.setLanguage(Locale.JAPANESE) < TextToSpeech.LANG_AVAILABLE) return false
        val here = talks.voices?.filter { it.locale.language == "ja" && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        // Some engines do not list their voices. Then the language alone has to do.
            ?: return talks.voice?.isNetworkConnectionRequired != true
        val best = here.maxByOrNull { it.quality } ?: return false
        return talks.setVoice(best) == TextToSpeech.SUCCESS
    }

    override fun say(kana: String, slow: Boolean) {
        val talks = speech ?: return
        talks.setSpeechRate(if (slow) SLOW else NORMAL)
        talks.speak(kana, TextToSpeech.QUEUE_FLUSH, null, "tabiji")
    }

    override fun stop() { speech?.stop() }

    private companion object {
        const val NORMAL = 0.9f
        const val SLOW = 0.55f
    }
}
