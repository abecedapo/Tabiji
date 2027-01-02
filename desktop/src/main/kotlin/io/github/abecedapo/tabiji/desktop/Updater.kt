package io.github.abecedapo.tabiji.desktop

import io.github.abecedapo.tabiji.game.Update
import io.github.abecedapo.tabiji.game.UpdateState
import io.github.abecedapo.tabiji.game.Updates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/** Where releases are listed and files come from. Only this address and what it points to on GitHub is ever asked. */
interface Releases {
    /** The newest release as GitHub describes it, or null without a connection. */
    fun latest(): JsonObject?
    fun open(address: String): InputStream
}

class GitHubReleases(private val repository: String = "abecedapo/Tabiji") : Releases {
    override fun latest(): JsonObject? = runCatching { Json.parseToJsonElement(read("https://api.github.com/repos/$repository/releases/latest").use { it.readBytes().decodeToString() }).jsonObject }.getOrNull()

    override fun open(address: String): InputStream {
        require(address.startsWith("https://github.com/$repository/releases/download/", ignoreCase = true)) { "Not a file of this game: $address" }
        return read(address)
    }

    private fun read(address: String): InputStream = (URI(address).toURL().openConnection() as HttpURLConnection).run {
        connectTimeout = 10_000
        readTimeout = 30_000
        setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        setRequestProperty("User-Agent", "Tabiji")
        check(responseCode == 200) { "Answer $responseCode" }
        inputStream
    }
}

/** A file on this computer in place of a release, as if it were a much newer version. */
class LocalRelease(private val file: File, private val java: String = Runtime.version().feature().toString()) : Releases {
    private val bytes by lazy { file.readBytes() }

    override fun latest(): JsonObject = buildJsonObject {
        put("tag_name", "v$VERSION")
        putJsonArray("assets") {
            addJsonObject {
                put("name", "Tabiji-$VERSION-update-java$java.zip")
                put("digest", "sha256:" + MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
                put("browser_download_url", file.name)
            }
        }
    }

    override fun open(address: String): InputStream = bytes.inputStream()

    companion object { const val VERSION = "999.0.0" }
}

/**
 * Brings a new version from the releases on GitHub. The game is a folder with a small starter, a Java and the jars of
 * the game. The starter reads a list of jars when it starts, so an update puts the new jars into a folder of their own
 * and then exchanges that list in one step. Nothing that is running is touched, and whatever goes wrong before that
 * step leaves the old version as it was. The old jars are removed at the next start.
 *
 * A file is only used if it has the checksum that GitHub shows for it, and if it needs no newer Java than this one.
 */
class Updater(
    /** The folder with the jars, or null if the game was not started from its own folder. */
    private val app: File?,
    private val version: String,
    private val releases: Releases = GitHubReleases(),
    private val java: String = Runtime.version().feature().toString(),
    private val restart: () -> Unit = {},
) : Updates {
    private val mutable = MutableStateFlow(if (app == null || !Files.isWritable(app.toPath())) Update(UpdateState.UNAVAILABLE) else Update(UpdateState.UNKNOWN))
    override val state: StateFlow<Update> = mutable.asStateFlow()

    /** Removes what an earlier update has left behind. */
    fun tidy() {
        val folder = app ?: return
        val used = lists(folder).flatMap { it.readLines() }.mapNotNull { Regex("""app\.classpath=\${'$'}APPDIR\\(.+)""").matchEntire(it)?.groupValues?.get(1)?.replace('\\', '/') }.toSet()
        if (used.isEmpty()) return
        folder.listFiles().orEmpty().filter { it.isDirectory && VERSION.matches(it.name) && used.none { u -> u.startsWith(it.name + "/") } }.forEach { it.deleteRecursively() }
        // Jars of the first version lie directly in the folder. Once nothing names them, they are only in the way.
        if (used.none { '/' !in it }) folder.listFiles().orEmpty().filter { it.isFile && it.extension == "jar" }.forEach { it.delete() }
        folder.listFiles().orEmpty().filter { it.name.startsWith(PART) }.forEach { it.deleteRecursively() }
    }

    override fun look() {
        val now = mutable.value.state
        if (now == UpdateState.UNAVAILABLE || now == UpdateState.LOOKING || now == UpdateState.LOADING || now == UpdateState.READY) return
        mutable.value = Update(UpdateState.LOOKING)
        thread(isDaemon = true, name = "updates") { mutable.value = runCatching(::bring).getOrElse { Update(UpdateState.FAILED) } }
    }

    /** Looks now and then every [pause] milliseconds for as long as the game is open, if the player [wants] that. */
    fun keepLooking(pause: Long = HOUR, wants: () -> Boolean) {
        thread(isDaemon = true, name = "update clock") {
            while (mutable.value.state != UpdateState.UNAVAILABLE && mutable.value.state != UpdateState.READY) {
                if (wants()) look()
                Thread.sleep(pause)
            }
        }
    }

    override fun restartNow() {
        if (mutable.value.state == UpdateState.READY) restart()
    }

    internal fun bring(): Update {
        val folder = app ?: return Update(UpdateState.UNAVAILABLE)
        val release = releases.latest() ?: return Update(UpdateState.FAILED)
        val new = release["tag_name"]?.jsonPrimitive?.content.orEmpty().removePrefix("v")
        if (!VERSION.matches(new) || !newer(new, version)) return Update(UpdateState.CURRENT)
        val file = release["assets"]?.jsonArray.orEmpty().map { it.jsonObject }.firstOrNull { it["name"]?.jsonPrimitive?.content == "Tabiji-$new-update-java$java.zip" }
            // It needs another Java, so the whole game has to be fetched by hand once.
            ?: return Update(UpdateState.BY_HAND, new)
        val sum = file["digest"]?.jsonPrimitive?.content.orEmpty().removePrefix("sha256:")
        check(sum.length == 64) { "No checksum" }
        mutable.value = Update(UpdateState.LOADING, new)
        val part = File(folder, "$PART$new.zip")
        val unpacked = File(folder, "$PART$new")
        try {
            val seen = MessageDigest.getInstance("SHA-256")
            releases.open(file.getValue("browser_download_url").jsonPrimitive.content).use { from ->
                part.outputStream().use { to ->
                    val block = ByteArray(1 shl 16)
                    var all = 0L
                    while (true) {
                        val n = from.read(block)
                        if (n < 0) break
                        all += n
                        check(all <= LARGEST) { "Too large" }
                        seen.update(block, 0, n)
                        to.write(block, 0, n)
                    }
                }
            }
            check(MessageDigest.isEqual(seen.digest(), sum.chunked(2).map { it.toInt(16).toByte() }.toByteArray())) { "Wrong checksum" }
            unpacked.deleteRecursively()
            val names = unpack(part, unpacked)
            check(names.isNotEmpty() && File(unpacked, MAIN).readText().trim().matches(Regex("[A-Za-z0-9_.]+"))) { "Not an update" }
            val home = File(folder, new)
            home.deleteRecursively()
            Files.move(unpacked.toPath(), home.toPath(), StandardCopyOption.ATOMIC_MOVE)
            lists(folder).forEach { exchange(it, new, names, File(home, MAIN).readText().trim()) }
            return Update(UpdateState.READY, new)
        } finally {
            part.delete()
            unpacked.deleteRecursively()
        }
    }

    /** Only jars and the name of the main class, and nothing outside of the folder. */
    private fun unpack(zip: File, to: File): List<String> = buildList {
        to.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name
                if (e.isDirectory) continue
                check(name == MAIN || JAR.matches(name)) { "Unexpected file $name" }
                File(to, name).outputStream().use { z.copyTo(it) }
                if (name != MAIN) add(name)
            }
        }
    }.sorted()

    /** One list for each starter. Everything in it but the jars and the version stays as it is. */
    private fun exchange(list: File, new: String, jars: List<String>, main: String) {
        val lines = list.readLines()
        val at = lines.indexOfFirst { it.startsWith("app.classpath=") }
        check(at >= 0) { "Unknown list" }
        val rest = lines.filterNot { it.startsWith("app.classpath=") }.map { if (it.startsWith("app.mainclass=")) "app.mainclass=$main" else if (it.startsWith("java-options=-Djpackage.app-version=")) "java-options=-Djpackage.app-version=$new" else it }
        val text = (rest.take(at) + jars.map { "app.classpath=\$APPDIR\\$new\\$it" } + rest.drop(at)).joinToString("\r\n", postfix = "\r\n")
        val fresh = File(list.parentFile, "$PART${list.name}")
        fresh.writeText(text)
        Files.move(fresh.toPath(), list.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun lists(folder: File) = folder.listFiles().orEmpty().filter { it.extension == "cfg" && !it.name.startsWith(PART) }

    companion object {
        private const val HOUR = 3_600_000L
        private const val PART = "new-"
        private const val MAIN = "main.txt"
        private const val LARGEST = 400L shl 20
        private val VERSION = Regex("""\d{1,4}\.\d{1,4}\.\d{1,4}""")
        private val JAR = Regex("""[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\.jar""")

        internal fun newer(a: String, b: String): Boolean = a.split('.').map { it.toInt() }.zip(b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> x > y } == true

        /** The folder of the game that is running, when the starter has started it. */
        fun folder(): File? = System.getProperty("jpackage.app-path")?.let { File(it).absoluteFile.parentFile?.resolve("app") }?.takeIf { it.isDirectory }
    }
}
