plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/** The screens, drawn by the same code on phones and computers. */
kotlin {
    android {
        namespace = "io.github.abecedapo.tabiji.ui"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    jvm("desktop") {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":core:session"))
            api(project(":core:anki"))
            api(libs.compose.ui)
            api(libs.compose.foundation)
            implementation(libs.coroutines.core)
            implementation(libs.serialization.json)
        }
    }
}
