package io.github.abecedapo.tabiji.desktop

import io.github.abecedapo.tabiji.game.UpdateState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdaterTest {
    private val folder: File = Files.createTempDirectory("tabiji").toFile().resolve("app").also { it.mkdirs() }
    private val list = File(folder, "Tabiji.cfg")
    private val second = File(folder, "Tabiji - second player.cfg")

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } } }.toByteArray()
    private fun sum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class Fake(val version: String, val file: ByteArray, val digest: String, val java: String = "21") : Releases {
        var asked = 0
        override fun latest(): JsonObject = Json.parseToJsonElement("""{"tag_name": "v$version", "assets": [{"name": "Tabiji-$version-Windows.zip", "digest": "sha256:00", "browser_download_url": "x"}, {"name": "Tabiji-$version-update-java$java.zip", "digest": "$digest", "browser_download_url": "https://github.com/abecedapo/Tabiji/releases/download/v$version/u.zip"}]}""").jsonObject
        override fun open(address: String): InputStream = file.inputStream().also { asked++ }
    }

    init {
        val text = listOf("[Application]", "app.mainclass=old.MainKt", "app.classpath=\$APPDIR\\desktop.jar", "app.classpath=\$APPDIR\\ui.jar", "", "[JavaOptions]", "java-options=-Djpackage.app-version=0.13.0", "java-options=-Xmx512m").joinToString("\r\n", postfix = "\r\n")
        list.writeText(text)
        second.writeText(text.replace("[JavaOptions]", "[ArgOptions]\r\narguments=--profile=2\r\n\r\n[JavaOptions]"))
        File(folder, "desktop.jar").writeText("old"); File(folder, "ui.jar").writeText("old")
    }

    private fun updater(releases: Releases, version: String = "0.13.0") = Updater(folder, version, releases, "21")
    private val good = zip("main.txt" to "io.github.abecedapo.tabiji.desktop.MainKt\n", "desktop-1.jar" to "new", "ui-1.jar" to "new too")

    @Test
    fun `a new version begins with the next start, and the old one is tidied away after it`() {
        val before = list.readText()
        assertEquals(UpdateState.READY, updater(Fake("0.14.0", good, "sha256:" + sum(good))).bring().state)
        val after = list.readLines()
        assertEquals(listOf("app.classpath=\$APPDIR\\0.14.0\\desktop-1.jar", "app.classpath=\$APPDIR\\0.14.0\\ui-1.jar"), after.filter { it.startsWith("app.classpath") })
        assertTrue("app.mainclass=io.github.abecedapo.tabiji.desktop.MainKt" in after && "java-options=-Djpackage.app-version=0.14.0" in after && "java-options=-Xmx512m" in after)
        assertTrue("the second player keeps his own line", "arguments=--profile=2" in second.readLines() && second.readText().contains("0.14.0"))
        assertEquals("the lines keep their order and their ends", before.count { it == '\n' }, list.readText().count { it == '\n' })
        assertTrue("what is running stays until the next start", File(folder, "ui.jar").exists())
        updater(Fake("0.14.0", good, ""), "0.14.0").tidy()
        assertFalse(File(folder, "ui.jar").exists())
        assertEquals("new too", File(folder, "0.14.0/ui-1.jar").readText())
        // The one after that.
        val next = zip("main.txt" to "a.MainKt", "one.jar" to "1")
        assertEquals(UpdateState.READY, updater(Fake("0.15.2", next, "sha256:" + sum(next)), "0.14.0").bring().state)
        updater(Fake("0.15.2", next, ""), "0.15.2").tidy()
        assertEquals(setOf("Tabiji.cfg", "Tabiji - second player.cfg", "0.15.2"), folder.list()!!.toSet())
    }

    @Test
    fun `whatever is not right changes nothing`() {
        val before = list.readBytes()
        fun fails(file: ByteArray, digest: String = "sha256:" + sum(file)) {
            assertTrue(runCatching { updater(Fake("0.14.0", file, digest)).bring() }.isFailure)
            assertArrayEquals(before, list.readBytes())
            assertEquals("nothing is left behind", setOf("Tabiji.cfg", "Tabiji - second player.cfg", "desktop.jar", "ui.jar"), folder.list()!!.toSet())
        }
        fails(good, "sha256:" + "0".repeat(64))
        fails(good, "")
        fails(zip("main.txt" to "a.MainKt", "../evil.jar" to "x"))
        fails(zip("main.txt" to "a.MainKt", "sub/evil.jar" to "x"))
        fails(zip("main.txt" to "a.MainKt", "start.exe" to "x"))
        fails(zip("main.txt" to "a.MainKt\r\njava-options=-agentpath:x", "a.jar" to "x"))
        fails(zip("a.jar" to "x"))
    }

    @Test
    fun `only newer versions are fetched`() {
        for (old in listOf("0.13.0", "0.12.9", "0.9.0")) Fake(old, good, "sha256:" + sum(good)).let { assertEquals(UpdateState.CURRENT, updater(it).bring().state); assertEquals(0, it.asked) }
        assertTrue(Updater.newer("0.13.1", "0.13.0") && Updater.newer("0.14.0", "0.13.9") && Updater.newer("1.0.0", "0.99.0") && !Updater.newer("0.13.0", "0.13.0-test"))
        assertEquals("another Java has to be fetched by hand", UpdateState.BY_HAND, updater(Fake("0.14.0", good, "sha256:" + sum(good), java = "25")).bring().state)
        assertEquals(UpdateState.UNAVAILABLE, Updater(null, "0.13.0").state.value.state)
        assertTrue("nothing is read from anywhere else", runCatching { GitHubReleases().open("https://example.org/a.zip") }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `a file on this computer can stand in for a release`() {
        val file = File(folder.parentFile, "update.zip").apply { writeBytes(good) }
        assertEquals(UpdateState.READY, updater(LocalRelease(file, "21")).bring().state)
        assertTrue(list.readText().contains("\\${LocalRelease.VERSION}\\ui-1.jar"))
    }

    @Test
    fun `a game that stays open finds a release that comes later, and one that is not wanted never`() {
        var out = "0.13.0"
        val releases = object : Releases {
            override fun latest() = if (out.isEmpty()) null else Fake(out, good, "sha256:" + sum(good)).latest()
            override fun open(address: String) = good.inputStream()
        }
        fun wait(for_: () -> Boolean): Boolean { repeat(200) { if (for_()) return true; Thread.sleep(20) }; return false }
        val silent = updater(releases).apply { keepLooking(20) { false } }
        val game = updater(releases).apply { keepLooking(20) { true } }
        assertTrue(wait { game.state.value.state == UpdateState.CURRENT })
        out = ""
        assertTrue("without a connection it just tries again", wait { game.state.value.state == UpdateState.FAILED })
        out = "0.13.1"
        assertTrue(wait { game.state.value.state == UpdateState.READY })
        assertEquals("0.13.1", game.state.value.version)
        assertEquals(UpdateState.UNKNOWN, silent.state.value.state)
    }
}
