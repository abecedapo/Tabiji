plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:rules"))
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}

tasks.test {
    // The content names drawings, so a test compares it with the drawings of the game.
    systemProperty("art", rootProject.file("app/src/main/assets/art.json").path)
    inputs.file(rootProject.file("app/src/main/assets/art.json"))
}
