package io.github.abecedapo.tabiji.desktop

import io.github.abecedapo.tabiji.game.Voice
import io.github.abecedapo.tabiji.game.VoiceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.BufferedReader
import java.io.IOException
import java.util.Base64
import kotlin.concurrent.thread

/**
 * The voices of Windows, spoken through a small helper that runs as long as the game. It gets each text over its input,
 * packed so that nothing in it can be taken for a command, and it needs no internet.
 */
class ComputerVoice(private val language: String = "ja-JP", private val start: () -> Process? = { helper(language) }) : Voice {
    private val mutable = MutableStateFlow(VoiceState.LOOKING)
    override val state: StateFlow<VoiceState> = mutable
    override val howToAdd = "This computer has no Japanese voice yet. In the settings of Windows open Time and language, then Speech, and add the Japanese voice. It is free. Then start Tabiji again, and you can train your ears here."
    private var process: Process? = null
    private var answers: BufferedReader? = null

    /** Starting the helper takes a moment, so it happens beside the game. */
    fun look(): Thread = thread(isDaemon = true, name = "voice") {
        val found = try {
            process = start()
            answers = process?.inputStream?.bufferedReader()
            answers?.readLine()?.trim()
        } catch (_: IOException) {
            null
        }
        mutable.value = if (found == "ready") VoiceState.READY else VoiceState.MISSING
        if (found != "ready") process?.destroy()
    }

    override fun say(kana: String, slow: Boolean) = send((if (slow) "s " else "n ") + pack(kana))
    override fun stop() = send("q")

    /** Only for the check on Windows: speaks into memory and returns how many bytes of sound came out. */
    fun measure(text: String): Int {
        send("t " + pack(text))
        return answers?.readLine()?.trim()?.toIntOrNull() ?: 0
    }

    private fun pack(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())

    @Synchronized
    private fun send(line: String) {
        if (mutable.value != VoiceState.READY) return
        try {
            process?.outputStream?.run { write((line + "\n").toByteArray()); flush() }
        } catch (_: IOException) {
            // The helper is gone. The game goes on without it.
            mutable.value = VoiceState.MISSING
        }
    }

    private companion object {
        fun helper(language: String): Process? {
            if (!System.getProperty("os.name").startsWith("Windows")) return null
            val script = ComputerVoice::class.java.getResourceAsStream("/voice.ps1")!!.use { it.readBytes().decodeToString() }
            return ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", script.replace("\r", "").lines().filter { !it.trim().startsWith("#") }.joinToString("\n"))
                .apply { environment()["TABIJI_LANGUAGE"] = language }
                .redirectError(ProcessBuilder.Redirect.DISCARD).start()
        }
    }
}
