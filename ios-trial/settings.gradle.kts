// Trial only: Kit's own Android source files, built for iPhone. Not part of the Android build.
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    plugins {
        id("org.jetbrains.kotlin.multiplatform") version "2.5.0"
        id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
        id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0"
        id("org.jetbrains.compose") version "1.13.0"
    }
}
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "kit-ios-trial"
