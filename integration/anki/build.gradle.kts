plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.abecedapo.tabiji.anki"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    api(project(":core:anki"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
