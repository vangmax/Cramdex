// Code that is the same on Android and on the desktop (Windows, Linux, macOS). Both targets are JVMs, so the shared
// code may use java.io, java.util.zip and other JDK classes.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

room {
    schemaDirectory("$projectDir/schemas")
}


kotlin {
    // expect/actual classes (DeviceWords, Room's database constructor) are stable enough for this app.
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    android {
        namespace = "ch.max.exampdfsearch.shared"
        // 37.1 like the app: Compose 1.13 needs it (checkAndroidMainAarMetadata).
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 33
        // Compose resources (the app font) must be packed into the app.
        androidResources { enable = true }
        // The same bytecode level as the app module, so the app can inline shared functions.
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.androidx.room.runtime)
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.resources)
            implementation(libs.kmp.lifecycle.viewmodel.compose)
            implementation(libs.kmp.lifecycle.runtime.compose)
            implementation(libs.kotlinx.serialization.json)
            // LiteRT-LM has the same Kotlin API on Android and on the desktop, but two artifacts. The shared code is
            // compiled against the desktop one; each target then runs with its own.
            compileOnly(libs.litertlm.jvm)
        }
        androidMain.dependencies {
            implementation(libs.litertlm.android)
            implementation(libs.androidx.sqlite.framework)
        }
        jvmMain.dependencies {
            implementation(libs.litertlm.jvm)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.androidx.room.testing)
        }
    }
}

// Room writes its code for each platform (after the targets exist).
dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspJvm", libs.androidx.room.compiler)
}

// `./gradlew test` runs the shared tests too (the multiplatform plugin only has jvmTest and allTests).
tasks.register("test") { dependsOn("jvmTest") }

compose.resources {
    packageOfResClass = "ch.max.exampdfsearch.resources"
    publicResClass = true
}
