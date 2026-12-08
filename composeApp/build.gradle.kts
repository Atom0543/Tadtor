import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
    id("com.android.application")
}

kotlin {
    jvmToolchain(17)
    androidTarget()
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.components.resources)
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.6.0")
        }
        // plain-Java code (files, network) shared by Windows and Android
        val jvmCommonMain by creating { dependsOn(commonMain.get()) }
        val desktopMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
                implementation("com.microsoft.onnxruntime:onnxruntime:1.20.0")
                implementation("org.lwjgl:lwjgl:3.3.4")
                implementation("org.lwjgl:lwjgl-nfd:3.3.4")
                runtimeOnly("org.lwjgl:lwjgl:3.3.4:natives-windows")
                runtimeOnly("org.lwjgl:lwjgl-nfd:3.3.4:natives-windows")
            }
        }
        val desktopTest by getting {
            dependencies { implementation(kotlin("test")) }
        }
        androidMain.get().dependsOn(jvmCommonMain)
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
            // background removal on the phone, the same model as on Windows
            implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
        }
    }
}

android {
    namespace = "app.tadtor"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.tadtor"
        minSdk = 26
        targetSdk = 35
        // the bundled ffmpeg is built for 64-bit ARM only, so the AI runtime ships just that too
        ndk { abiFilters += "arm64-v8a" }
        versionCode = 226
        versionName = "0.2.26"
    }
    // ffmpeg is run as a program from the native library folder, so the libraries must be unpacked there on install
    packaging { jniLibs { useLegacyPackaging = true } }
}

// The Windows app carries its own ffmpeg: the one -PffmpegExe=... points to, else the one winget installed on this
// computer (Gyan.FFmpeg). Its licence and read-me (with where its source is) go along with it.
val ffmpegBundle = layout.buildDirectory.dir("ffmpeg-bundle")
val ffmpegExe: File? = (findProperty("ffmpegExe") as String?)?.let { file(it) }
    ?: File(System.getenv("LOCALAPPDATA") ?: "", "Microsoft/WinGet/Packages").listFiles { f -> f.name.startsWith("Gyan.FFmpeg") }
        ?.firstNotNullOfOrNull { pkg -> pkg.walk().maxDepth(4).firstOrNull { it.name == "ffmpeg.exe" } }
val bundleFfmpeg by tasks.registering(Copy::class) {
    doFirst { if (ffmpegExe?.isFile != true) throw GradleException("No ffmpeg.exe to bundle: install it with winget install ffmpeg, or pass -PffmpegExe=path") }
    into(ffmpegBundle.map { it.dir("windows") })
    ffmpegExe?.let { exe ->
        from(exe)
        val home = exe.parentFile.parentFile
        from(File(home, "LICENSE")) { rename { "ffmpeg-LICENSE.txt" } }
        from(File(home, "README.txt")) { rename { "ffmpeg-README.txt" } }
    }
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(bundleFfmpeg) }

compose.desktop {
    application {
        mainClass = "app.tadtor.MainKt"
        // hand unused memory back to Windows: a GC every 10 s while idle, and a heap that shrinks after it
        jvmArgs += listOf("-XX:+UseG1GC", "-XX:G1PeriodicGCInterval=10000", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Tadtor"
            packageVersion = "0.2.26"
            modules("java.instrument", "jdk.unsupported", "jdk.httpserver")
            // ffmpeg rides along in the app folder, so nothing else needs installing (see bundleFfmpeg)
            appResourcesRootDir.set(ffmpegBundle)
            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                dirChooser = true
                iconFile.set(project.file("icon/tadtor.ico"))
                upgradeUuid = "5d0f6c1e-8a3b-4f7e-9c2d-1b7a4e3f9a60"
            }
        }
    }
}

// Tests write projects into the build folder, never into the user's real %APPDATA%\Tadtor.
tasks.withType<Test>().configureEach {
    environment("APPDATA", layout.buildDirectory.dir("test-appdata").get().asFile.absolutePath)
}
