import java.util.Properties

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

val localProperties = Properties().apply {
    val file = settingsDir.resolve("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val gprUser = System.getenv("GITHUB_ACTOR") ?: localProperties.getProperty("gpr.user") ?: "androidexpert35"
val gprKey = System.getenv("GITHUB_TOKEN") ?: localProperties.getProperty("gpr.key") ?: ""

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // GeckoView is published to Mozilla's own Maven repo, not to Maven Central
        maven { url = uri("https://maven.mozilla.org/maven2") }
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/androidexpert35/CoreUI")
            credentials {
                username = gprUser
                password = gprKey
            }
        }
    }
}

rootProject.name = "IncognitAll - Private Browser"
include(":app")
 