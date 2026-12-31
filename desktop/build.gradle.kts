import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

val appVersion = "0.13.0"

fun setting(key: String): String {
    System.getenv(key)?.takeIf { it.isNotBlank() }?.let { return it }
    val source = rootProject.file("backend.properties")
    if (!source.exists()) return ""
    return Properties().apply { source.inputStream().use { load(it) } }.getProperty(key).orEmpty()
}

val buildInfo = tasks.register("buildInfo") {
    val lines = listOf("version=$appVersion", "url=${setting("SUPABASE_URL")}", "key=${setting("SUPABASE_KEY")}")
    val target = layout.buildDirectory.file("info/tabiji-build.properties")
    inputs.property("lines", lines)
    outputs.file(target)
    doLast { target.get().asFile.writeText(lines.joinToString("\n")) }
}

tasks.processResources {
    from(buildInfo)
    // The phone app owns these files, the computer uses the same ones.
    from(rootProject.file("app/src/main/res/font")) { into("fonts") }
    from(rootProject.file("app/src/main/assets"))
    from("icons/tabiji.png")
}

dependencies {
    implementation(project(":ui"))
    implementation(libs.serialization.json)
    implementation(libs.coroutines.swing)
    if (project.hasProperty("windowsJar")) {
        implementation(compose.desktop.windows_x64)
    } else {
        implementation(compose.desktop.currentOs)
    }
    testImplementation(testFixtures(project(":core:session")))
    testImplementation(testFixtures(project(":core:anki")))
    testImplementation(libs.junit)
}

/** Everything the Windows program needs, for tools/windows_zip.sh. Run with -PwindowsJar. */
tasks.register("windowsLibs") {
    val classes = tasks.jar.flatMap { it.archiveFile }
    val libraries = configurations.runtimeClasspath.map { it as FileCollection }
    val target = layout.buildDirectory.dir("windows-libs")
    inputs.files(classes, libraries)
    outputs.dir(target)
    doLast {
        val folder = target.get().asFile
        folder.deleteRecursively()
        folder.mkdirs()
        // Two libraries may share a file name, so each gets its place in the class path as a prefix.
        (listOf(classes.get().asFile) + libraries.get().files).forEachIndexed { i, jar ->
            jar.copyTo(folder.resolve("%02d-%s".format(i, jar.name)))
        }
    }
}

compose.desktop {
    application {
        mainClass = "io.github.abecedapo.tabiji.desktop.MainKt"
        jvmArgs += listOf("-Xmx512m")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Tabiji"
            packageVersion = appVersion
            description = "A co-op RPG for learning Japanese"
            modules("jdk.unsupported", "jdk.crypto.ec")
            windows {
                iconFile.set(project.file("icons/tabiji.ico"))
                menu = true
                perUserInstall = true
                upgradeUuid = "6b0a3f52-0a63-4e0e-9a53-6c8f6fbb0f21"
            }
            linux { iconFile.set(project.file("icons/tabiji.png")) }
        }
    }
}
