package io.github.abecedapo.tabiji.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.abecedapo.tabiji.anki.AnkiConnect
import io.github.abecedapo.tabiji.anki.AnkiSource
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.game.FileStore
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.game.NoSounds
import io.github.abecedapo.tabiji.game.Sounds
import io.github.abecedapo.tabiji.game.Updates
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.SupabaseTransport
import io.github.abecedapo.tabiji.ui.Invitation
import io.github.abecedapo.tabiji.ui.Platform
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.inputStream
import kotlin.io.path.outputStream

internal fun resource(name: String): ByteArray =
    Computer::class.java.getResourceAsStream("/$name")?.use { it.readBytes() } ?: error("Missing file $name")

val GameFont = FontFamily(
    Font("rounded-medium", resource("fonts/mplus_rounded_medium.ttf"), FontWeight.Medium),
    Font("rounded-extrabold", resource("fonts/mplus_rounded_extrabold.ttf"), FontWeight.ExtraBold),
)

fun loadArt(): ArtLibrary = ArtLibrary.parse(resource("art.json").decodeToString())

object BuildInfo {
    private val values = Properties().apply { load(resource("tabiji-build.properties").inputStream()) }
    val version: String = values.getProperty("version")

    fun server(): GameServer? {
        val url = values.getProperty("url").orEmpty()
        val key = values.getProperty("key").orEmpty()
        return if (url.isEmpty() || key.isEmpty()) null else SupabaseTransport(url, key)
    }
}

class Computer(override val updates: Updates? = null, override val sounds: Sounds = NoSounds) : Platform {
    override val version = BuildInfo.version
    override val anki: AnkiSource = AnkiConnect()
    override val voice = ComputerVoice()
    override val shareLabel = "Copy the code"
    override val showsKeys = true

    override fun requestAnki(onAnswer: () -> Unit) = onAnswer()

    override fun share(code: String, what: Invitation) =
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(code), null)

    /** The window listens for Escape, see Main.kt. */
    @Composable
    override fun Back(enabled: Boolean, onBack: () -> Unit) = Unit
}

/** Keeps the player in a small file in the user's own application folder. */
class FileMemory(private val file: Path) : Memory {
    private val values = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }
    private val files = FileStore(file.resolveSibling(file.fileName.toString().removeSuffix(".properties").replace("player", "save")).toFile())

    override fun read(key: String) = files.read(key)
    override fun write(key: String, text: String?) = files.write(key, text)
    override fun older(key: String) = files.older(key)

    private fun write(vararg pairs: Pair<String, String?>) {
        for ((key, value) in pairs) if (value == null) values.remove(key) else values.setProperty(key, value)
        file.parent.createDirectories()
        // Write beside the file first, so a crash never leaves half a player.
        val next = file.resolveSibling("${file.fileName}.new")
        next.outputStream().use { values.store(it, null) }
        Files.move(next, file, StandardCopyOption.REPLACE_EXISTING)
    }

    override var name: String
        get() = values.getProperty("name").orEmpty()
        set(value) = write("name" to value)

    override var taught: Boolean
        get() = values.getProperty("taught") == "true"
        set(value) = write("taught" to value.toString())

    override var identity: Identity?
        get() {
            val id = values.getProperty("player_id") ?: return null
            return Identity(id, values.getProperty("player_secret") ?: return null)
        }
        set(value) = write("player_id" to value?.playerId, "player_secret" to value?.secret)

    override var session: SessionInfo?
        get() {
            val id = values.getProperty("session_id") ?: return null
            return SessionInfo(
                sessionId = id,
                code = values.getProperty("session_code").orEmpty(),
                seed = values.getProperty("session_seed")?.toLongOrNull() ?: return null,
                size = values.getProperty("session_size")?.toIntOrNull() ?: return null,
                seat = values.getProperty("session_seat")?.toIntOrNull() ?: return null,
                foe = values.getProperty("session_foe") ?: "boar",
            )
        }
        set(value) = write(
            "session_id" to value?.sessionId,
            "session_code" to value?.code,
            "session_seed" to value?.seed?.toString(),
            "session_size" to value?.size?.toString(),
            "session_seat" to value?.seat?.toString(),
            "session_foe" to value?.foe,
        )

    companion object {
        /** A second [profile] is a second player on the same computer, handy for testing. */
        fun standard(profile: String): FileMemory {
            val home = System.getenv("APPDATA")?.let { Path.of(it, "Tabiji") } ?: Path.of(System.getProperty("user.home"), ".tabiji")
            return FileMemory(home.resolve(if (profile.isEmpty()) "player.properties" else "player-$profile.properties"))
        }
    }
}
