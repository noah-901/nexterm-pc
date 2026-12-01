import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "1.9.24"
    id("org.jetbrains.compose") version "1.6.11"
}

// version comes straight from Stats.kt
val statsText = file("Stats.kt").readText()
val appVersion = Regex("""const val APP_VERSION = "([^"]+)"""").find(statsText)?.groupValues?.get(1) ?: "1.0"
// MSI / EXE versions must be numeric x.y.z
val installerVersion = Regex("""(\d+)\.(\d+)""").find(appVersion)?.let { "${it.groupValues[1]}.${it.groupValues[2]}.0" } ?: "1.0.0"

kotlin { jvmToolchain(17) }

// all files sit in the repo root, so use the root as the source folder
sourceSets {
    main {
        kotlin {
            srcDir(".")
            exclude("**/*.kts", "build/**", ".gradle/**")
        }
        resources {
            srcDir(".")
            include("icon.png")
        }
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
    // audio decoders for javax.sound: mp3, ogg vorbis, flac
    implementation("com.googlecode.soundlibs:mp3spi:1.9.5.4")
    implementation("com.googlecode.soundlibs:vorbisspi:1.0.3.3")
    implementation("org.jflac:jflac-codec:1.5.2")
}

compose.desktop {
    application {
        mainClass = "com.nexterm.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "NexTerm"
            packageVersion = installerVersion
            description = "NexTerm - an eDEX-UI inspired terminal"
            vendor = "NexTerm"
            includeAllModules = true
            windows {
                iconFile.set(project.file("icon.ico"))
                menuGroup = "NexTerm"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "6f1c2f3e-8d1b-4b6e-9a54-2d7d3f0c91aa"
            }
        }
    }
}
