import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** Values come from the environment (GitHub Actions) or from local files Git ignores. */
fun setting(file: String, key: String): String? {
    System.getenv(key)?.takeIf { it.isNotBlank() }?.let { return it }
    val source = rootProject.file(file)
    if (!source.exists()) return null
    return Properties().apply { source.inputStream().use { load(it) } }.getProperty(key)?.takeIf { it.isNotBlank() }
}

android {
    namespace = "io.github.abecedapo.tabiji"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "io.github.abecedapo.tabiji"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "0.13.1"
        buildConfigField("String", "SUPABASE_URL", "\"${setting("backend.properties", "SUPABASE_URL").orEmpty()}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${setting("backend.properties", "SUPABASE_KEY").orEmpty()}\"")
    }

    signingConfigs {
        listOf("staging" to "TEST", "release" to "RELEASE").forEach { (name, prefix) ->
            val store = setting("signing.properties", "${prefix}_KEYSTORE_FILE")
            if (store != null) create(name) {
                storeFile = rootProject.file(store)
                storePassword = setting("signing.properties", "${prefix}_KEYSTORE_PASSWORD")
                keyAlias = setting("signing.properties", "${prefix}_KEY_ALIAS")
                keyPassword = setting("signing.properties", "${prefix}_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "Tabiji Debug")
        }
        create("staging") {
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            resValue("string", "app_name", "Tabiji Test")
            // Without the test key the build still works, but cannot update an installed test version.
            signingConfig = signingConfigs.findByName("staging") ?: signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        release {
            resValue("string", "app_name", "Tabiji")
            // Leaves out what is never called. The checks on GitHub play this build on an Android system.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.systemProperty("roborazzi.test.record", "true") }
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":integration:anki"))
    implementation(libs.activity.compose)
    implementation(libs.coroutines.android)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(testFixtures(project(":core:session")))
    testImplementation(testFixtures(project(":core:anki")))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
