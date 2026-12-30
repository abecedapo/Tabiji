package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.SessionInfo
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** What has to survive a closed app. */
interface Memory {
    var name: String
    var identity: Identity?
    var session: SessionInfo?

    /** Whether the player has already been shown how a fight works. */
    var taught: Boolean

    /** Longer texts by name, such as the save. Writing null removes one. */
    fun read(key: String): String?
    fun write(key: String, text: String?)

    /** The text before the last [write], if it is still there. */
    fun older(key: String): String? = null

    companion object {
        const val HERO = "hero"
        const val CLOUD = "cloud"
        const val POINTS = "points"
        const val TICKET = "ticket"
        const val STUDY = "study"
        const val STUDY_CLOUD = "study-cloud"

        /** How far today's contest is. */
        const val CONTEST = "contest"
    }
}

/**
 * One file for each text. A new version is written beside the old one and then takes its place, so
 * a crash or an empty battery leaves either the old or the new version, never half of one.
 */
class FileStore(private val folder: File) {
    fun read(key: String): String? = listOf(file(key), backup(key)).firstNotNullOfOrNull { f -> f.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } }

    fun write(key: String, text: String?) {
        if (text == null) {
            file(key).delete()
            backup(key).delete()
            return
        }
        folder.mkdirs()
        val next = File(folder, "$key.new")
        try {
            FileOutputStream(next).use { out ->
                out.write(text.toByteArray())
                out.fd.sync()
            }
        } catch (full: IOException) {
            // Half a file is of no use and takes the room that the next try needs.
            next.delete()
            throw full
        }
        val now = file(key)
        if (now.exists()) {
            backup(key).delete()
            now.renameTo(backup(key))
        }
        if (!next.renameTo(now)) throw IOException("Could not store $key")
    }

    /** The version before the last one, in case the newest cannot be read. */
    fun older(key: String): String? = backup(key).takeIf { it.exists() }?.readText()

    private fun file(key: String) = File(folder, "$key.json")
    private fun backup(key: String) = File(folder, "$key.old.json")
}

/**
 * Keeps what could not be written, usually because the device has no room left, and tries again with the next change.
 * The game goes on meanwhile. [open] hears whether something is still waiting.
 */
class PatientMemory(private val real: Memory) : Memory by real {
    var open: (Boolean) -> Unit = {}
    private val texts = LinkedHashMap<String, String?>()
    private val rest = LinkedHashMap<String, () -> Unit>()

    @Synchronized
    override fun read(key: String): String? = if (key in texts) texts[key] else real.read(key)

    override fun write(key: String, text: String?) = keep { texts[key] = text }

    override var name: String
        get() = real.name
        set(value) = keep { rest["name"] = { real.name = value } }

    override var taught: Boolean
        get() = real.taught
        set(value) = keep { rest["taught"] = { real.taught = value } }

    override var identity: Identity?
        get() = real.identity
        set(value) = keep { rest["identity"] = { real.identity = value } }

    override var session: SessionInfo?
        get() = real.session
        set(value) = keep { rest["session"] = { real.session = value } }

    private fun keep(add: () -> Unit) {
        synchronized(this) { add() }
        retry()
    }

    /** Writes everything that is waiting. Each piece stands for itself, so a small one may fit where a large one does not. */
    fun retry() {
        val waits = synchronized(this) {
            texts.entries.toList().forEach { (key, text) -> if (works { real.write(key, text) }) texts.remove(key) }
            rest.entries.toList().forEach { (key, set) -> if (works(set)) rest.remove(key) }
            texts.isNotEmpty() || rest.isNotEmpty()
        }
        open(waits)
    }

    private fun works(write: () -> Unit) = try { write(); true } catch (_: IOException) { false }
}

/** Where the cloud stood when this device last spoke to it. */
@Serializable
data class CloudMark(
    val revision: Int = 0,
    val hash: Int = 0,
    /** Saves on their way. If an answer gets lost, this tells our own save from another device's. */
    val pending: List<Int> = emptyList(),
)

/** A save that the player made by hand. */
@Serializable
data class RestorePoint(val label: String, val at: Long, val data: String)

/** Which version of the lessons the cloud has. */
@Serializable
data class StudyMark(val revision: Int = 0, val hash: Int = 0)
