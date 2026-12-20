plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "ch.max.exampdfsearch"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "ch.max.exampdfsearch"
        minSdk = 33
        targetSdk = 37
        // From appVersion in gradle.properties: 1.2.3 is versionCode 10203 and 1.0 is 10000, so each release is higher.
        val appVersion = providers.gradleProperty("appVersion").get()
        versionName = appVersion
        versionCode = (appVersion.split(".").map { it.toInt() } + listOf(0, 0)).let { (major, minor, patch) -> major * 10000 + minor * 100 + patch }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The measuring checks in androidTest/checks need the owner's real project and models and run for minutes.
        // Gradle's connected tests skip them; run one by hand with `adb shell am instrument -e class ...`.
        testInstrumentationRunnerArguments["notPackage"] = "ch.max.exampdfsearch.checks"
        // The only device is an arm64 tablet. This also keeps the app file smaller.
        ndk { abiFilters += "arm64-v8a" }
    }

    // The release key is never in the repository. The release build on GitHub gets it from secrets
    // (docs/development.md, "Releases"); locally set the same variables. Without them the release APK is unsigned.
    val releaseKey = System.getenv("CRAMDEX_KEYSTORE")?.let(::file)?.takeIf { it.isFile }
    signingConfigs {
        if (releaseKey != null) create("release") {
            storeFile = releaseKey
            storeType = "PKCS12"
            storePassword = System.getenv("CRAMDEX_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("CRAMDEX_KEY_ALIAS") ?: "cramdex"
            keyPassword = System.getenv("CRAMDEX_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseKey != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    sourceSets {
        getByName("androidTest").assets.directories.add("$rootDir/shared/schemas")
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.mlkit.text)
    implementation(libs.pdfium.android)
    implementation(libs.litertlm.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}

// room-testing reads the schema JSON with kotlinx.serialization. Room pins the core library to 1.7.3 while its own
// classes need 1.8.x, which crashes MigrationTestHelper. Only the test classpath is changed.
configurations.matching { it.name.contains("AndroidTest", ignoreCase = true) }.configureEach {
    resolutionStrategy.force(
        "org.jetbrains.kotlinx:kotlinx-serialization-bom:1.8.1",
        "org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1",
        "org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1",
        "org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1",
        "org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.8.1",
    )
}
