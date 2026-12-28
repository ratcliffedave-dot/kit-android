plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

// The point of the trial: these are the Android app's own files, compiled for iPhone without any change.
val shared = listOf(
    "AppState.kt", "ui/Theme.kt", "ui/Components.kt", "ui/KitParts.kt", "ui/HomeScreen.kt",
    "ui/PlanScreen.kt", "ui/PackScreen.kt", "ui/CheckScreens.kt", "ui/ListScreens.kt",
)
val copyShared by tasks.registering(Sync::class) {
    from("../app/src/main/java/kit/app") { include(shared); into("app") }
    from("../core/src/main/kotlin") { into("core") }
    into(layout.buildDirectory.dir("shared"))
}
val copyTests by tasks.registering(Sync::class) {
    from("../core/src/test/kotlin")
    into(layout.buildDirectory.dir("sharedTests"))
}

kotlin {
    applyDefaultHierarchyTemplate()
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework { baseName = "KitShared"; isStatic = true; binaryOption("bundleId", "com.blueliner.kit.trial.shared") }
    }
    sourceSets {
        iosMain {
            kotlin.srcDir(copyShared.map { it.destinationDir })
            kotlin.srcDir("src")
            dependencies {
                implementation("org.jetbrains.compose.material3:material3:1.13.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
                implementation("org.jetbrains.compose.ui:ui:1.13.0")
                implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.7.1")
            }
        }
        iosTest {
            kotlin.srcDir(copyTests.map { it.destinationDir })
            kotlin.srcDir("testSrc")
            dependencies { implementation(kotlin("test")) }
        }
    }
}
