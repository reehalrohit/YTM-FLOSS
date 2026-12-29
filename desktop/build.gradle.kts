import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

val desktopVersion = "1.9.16"
val javafxVersion = "21.0.7"
val osName = System.getProperty("os.name").lowercase()
val osArch = System.getProperty("os.arch").lowercase()
val javafxPlatform = when {
    osName.contains("win") -> "win"
    osName.contains("mac") || osName.contains("darwin") -> {
        if (osArch.contains("aarch64") || osArch.contains("arm64")) "mac-aarch64" else "mac"
    }
    else -> "linux"
}

group = "io.github.reehalrohit.ytmfloss"
version = desktopVersion

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    // Coroutines (Swing dispatcher ensures smooth UI updates alongside JavaFX audio)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")

    // Core extraction & networking (shared versions with Android :app)
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")

    // Native embedded audio playback (M4A/AAC/MP3 on Windows/macOS/Linux with zero external installs)
    implementation("org.openjfx:javafx-base:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-graphics:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-media:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-swing:$javafxVersion:$javafxPlatform")

    // Logging binding for SLF4J used transitively by some dependencies
    runtimeOnly("org.slf4j:slf4j-nop:2.0.17")

    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "io.github.reehalrohit.ytmfloss.desktop.MainKt"
        jvmArgs += listOf(
            "-Xms64m",
            "-Xmx384m",
            "-XX:+UseG1GC",
            "-XX:+UseStringDeduplication",
            "-XX:MaxGCPauseMillis=40",
            "-XX:G1HeapRegionSize=4m",
            "-XX:MinHeapFreeRatio=15",
            "-XX:MaxHeapFreeRatio=40",
            "-Dfile.encoding=UTF-8"
        )

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = "YTM-Floss"
            packageVersion = desktopVersion
            description = "Ad-free open-source YouTube Music player for desktop"
            vendor = "reehalrohit"
            copyright = "GPL-3.0"
            licenseFile.set(rootProject.file("LICENSE"))

            modules("jdk.httpserver", "java.desktop", "java.logging", "java.sql", "jdk.unsupported", "jdk.crypto.ec")

            windows {
                menuGroup = "YTM Floss"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "9B1F68C3-7A9C-4E12-A2D8-74B956F90C11"
            }
            linux {
                packageName = "ytm-floss"
                menuGroup = "AudioVideo"
                debMaintainer = "reehalrohit@users.noreply.github.com"
            }
            macOS {
                bundleID = "io.github.reehalrohit.ytmfloss.desktop"
            }
        }
    }
}
