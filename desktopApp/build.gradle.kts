// Cramdex for Windows, Linux and macOS: the shared screens and services in a desktop window.
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// PDFium is called through Java's Foreign Function API (final since Java 22).
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_22) } }
java { sourceCompatibility = JavaVersion.VERSION_22; targetCompatibility = JavaVersion.VERSION_22 }

/** The platform this build is for: Tesseract's natives and PDFium are per platform. */
val hostOs: String = System.getProperty("os.name").lowercase()
val hostArch: String = System.getProperty("os.arch").lowercase()
val isArm = hostArch == "aarch64" || hostArch == "arm64"
val javacppPlatform = when {
    hostOs.startsWith("windows") -> "windows-x86_64"
    hostOs.startsWith("mac") -> if (isArm) "macosx-arm64" else "macosx-x86_64"
    else -> if (isArm) "linux-arm64" else "linux-x86_64"
}
/** Compose's name for the folder of platform files (appResources/<this>). */
val composeResourceOs = when {
    hostOs.startsWith("windows") -> "windows-x64"
    hostOs.startsWith("mac") -> if (isArm) "macos-arm64" else "macos-x64"
    else -> if (isArm) "linux-arm64" else "linux-x64"
}
/** pdfium-binaries' name for the same platform. */
val pdfiumPlatform = when (composeResourceOs) {
    "windows-x64" -> "win-x64"
    "macos-arm64" -> "mac-arm64"
    "macos-x64" -> "mac-x64"
    "linux-arm64" -> "linux-arm64"
    else -> "linux-x64"
}

dependencies {
    implementation(project(":shared"))
    // Compose for this computer's system (each package is built on its own system, see docs/development.md).
    implementation(libs.cmp.desktop)
    implementation(libs.cmp.desktop.get().let { "${it.module.group}:desktop-jvm-$composeResourceOs:${it.version}" })
    implementation(libs.cmp.resources)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.kmp.lifecycle.viewmodel.compose)
    implementation(libs.kmp.lifecycle.runtime.compose)
    implementation(libs.litertlm.jvm)
    implementation(libs.bytedeco.tesseract)
    implementation(variantOf(libs.bytedeco.tesseract) { classifier(javacppPlatform) })
    implementation(variantOf(libs.bytedeco.leptonica) { classifier(javacppPlatform) })
    implementation(variantOf(libs.bytedeco.javacpp) { classifier(javacppPlatform) })
    testImplementation(libs.junit)
    testImplementation(libs.cmp.ui.test.junit4)
    testImplementation(libs.kotlinx.serialization.json)
}

/** PDFium build and Tesseract language data (the fast English and German models). */
val pdfiumRelease = "chromium/8206"
val appResources = layout.projectDirectory.dir("appResources")

val fetchNative = tasks.register("fetchNative") {
    description = "Downloads PDFium for this platform and the OCR language files into appResources/."
    val pdfiumDir = appResources.dir(composeResourceOs)
    val tessDir = appResources.dir("common/tessdata")
    outputs.dir(pdfiumDir)
    outputs.dir(tessDir)
    doLast {
        fun download(url: String, target: File) {
            if (target.isFile && target.length() > 0) return
            target.parentFile.mkdirs()
            val part = File(target.path + ".part")
            uri(url).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(target)) { "cannot write $target" }
        }
        val lib = when {
            pdfiumPlatform.startsWith("win") -> "bin/pdfium.dll"
            pdfiumPlatform.startsWith("mac") -> "lib/libpdfium.dylib"
            else -> "lib/libpdfium.so"
        }
        val libFile = pdfiumDir.file(lib.substringAfter('/')).asFile
        if (!libFile.isFile) {
            val tgz = layout.buildDirectory.file("tmp/pdfium-$pdfiumPlatform.tgz").get().asFile
            download("https://github.com/bblanchon/pdfium-binaries/releases/download/$pdfiumRelease/pdfium-$pdfiumPlatform.tgz", tgz)
            copy {
                from(tarTree(resources.gzip(tgz))) { include(lib, "LICENSE"); eachFile { path = name } }
                into(pdfiumDir)
                includeEmptyDirs = false
            }
            pdfiumDir.file("LICENSE").asFile.takeIf { it.exists() }?.renameTo(pdfiumDir.file("PDFIUM-LICENSE").asFile)
        }
        for (lang in listOf("eng", "deu")) {
            download("https://github.com/tesseract-ocr/tessdata_fast/raw/main/$lang.traineddata", tessDir.file("$lang.traineddata").asFile)
        }
    }
}

compose.desktop {
    application {
        mainClass = "ch.max.exampdfsearch.desktop.MainKt"
        // The packages need a JDK with jpackage; Android Studio's JDK has none. CRAMDEX_PACKAGE_JDK points at another.
        System.getenv("CRAMDEX_PACKAGE_JDK")?.let { javaHome = it }
        // add-opens: the app names its window class on Linux, so the desktop shows its icon (Main.kt).
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED", "-Xmx6g", "--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
        nativeDistributions {
            appResourcesRootDir.set(appResources)
            // The AppImage is made from createDistributable by the release workflow (appimagetool).
            targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "Cramdex"
            // appVersion from gradle.properties, shared with Android. MSI needs MAJOR.MINOR.BUILD, so 1.0 becomes 1.0.0.
            packageVersion = providers.gradleProperty("appVersion").get().split(".").let { (it + listOf("0", "0")).take(3) }.joinToString(".")
            description = "Search your own lecture PDFs during an exam, offline."
            vendor = "Cramdex"
            copyright = "Copyright (c) 2026 Max Vangsted. MIT License."
            licenseFile.set(rootProject.file("LICENSE"))
            // From :desktopApp:suggestRuntimeModules, plus java.net.http.
            modules("java.instrument", "java.sql", "jdk.management", "jdk.unsupported", "java.net.http")
            // Icons: made by tools/icon/make_icons.py from branding/cramdex-icon.svg.
            linux {
                iconFile.set(project.file("icons/cramdex.png"))
                packageName = "cramdex"
                appCategory = "Education"
                menuGroup = "Education"
                shortcut = true
            }
            windows {
                iconFile.set(project.file("icons/cramdex.ico"))
                // Never change this id: Windows uses it to replace an older Cramdex when a new one is installed.
                upgradeUuid = "92dc6119-9366-42ba-8694-3d8fd8bddd40"
                perUserInstall = true // no administrator rights needed
                dirChooser = true
                menu = true
                menuGroup = "Cramdex"
                shortcut = true
            }
            macOS {
                iconFile.set(project.file("icons/cramdex.icns"))
                bundleID = "ch.max.cramdex"
            }
        }
    }
}

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(fetchNative) }

// The tests find PDFium and the OCR data in appResources/.
tasks.test {
    workingDir = projectDir
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Xmx6g")
    dependsOn(fetchNative)
    // Native log lines of the checks go straight to the terminal.
    testLogging { showStandardStreams = true }
}

// Prints the test classpath, to run a check with plain `java` (native crash messages are then not lost).
tasks.register("printTestClasspath") {
    val cp = sourceSets["test"].runtimeClasspath
    doLast { println(cp.asPath) }
}

// Linux, when running with Gradle: installs a launcher file and the icon in the user's folder, so GNOME and KDE show the
// Cramdex icon for the window (it matches StartupWMClass to the window class set in Main.kt) and list "Cramdex" in the
// app overview. The .deb package brings its own. Remove with: rm ~/.local/share/applications/cramdex-dev.desktop
// ~/.local/share/icons/hicolor/512x512/apps/cramdex.png
tasks.register("installLinuxLauncher") {
    group = "distribution"
    description = "Linux: installs a launcher with the Cramdex icon for ./gradlew :desktopApp:run."
    val icon = project.file("icons/cramdex.png")
    val root = rootProject.projectDir
    doLast {
        val home = File(System.getProperty("user.home"), ".local/share")
        val iconTarget = File(home, "icons/hicolor/512x512/apps/cramdex.png")
        iconTarget.parentFile.mkdirs()
        icon.copyTo(iconTarget, overwrite = true)
        val desktop = File(home, "applications/cramdex-dev.desktop")
        desktop.parentFile.mkdirs()
        val javaHome = System.getProperty("java.home")
        desktop.writeText(
            """
            [Desktop Entry]
            Type=Application
            Name=Cramdex
            Comment=Search your exam PDFs
            Icon=cramdex
            Exec=env "JAVA_HOME=$javaHome" "${root.absolutePath}/gradlew" -q -p "${root.absolutePath}" :desktopApp:run
            Path=${root.absolutePath}
            Terminal=false
            Categories=Education;
            StartupWMClass=cramdex-Cramdex
            """.trimIndent() + "\n",
        )
        println("Installed ${desktop.path} and ${iconTarget.path}")
    }
}
