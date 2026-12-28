pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "tabiji"
include(":core:rules", ":core:learn", ":core:world", ":core:session", ":core:anki", ":ui", ":integration:anki", ":app", ":desktop")
