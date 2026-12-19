// Code that is the same on Android and on the desktop (Windows, Linux, macOS). Both targets are JVMs, so the shared
// code may use java.io, java.util.zip and other JDK classes.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    android {
        namespace = "ch.max.exampdfsearch.shared"
        compileSdk = 37
        minSdk = 33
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
            // LiteRT-LM has the same Kotlin API on Android and on the desktop, but two artifacts. The shared code is
            // compiled against the desktop one; each target then runs with its own.
            compileOnly(libs.litertlm.jvm)
        }
        androidMain.dependencies {
            implementation(libs.litertlm.android)
        }
        jvmMain.dependencies {
            implementation(libs.litertlm.jvm)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// `./gradlew test` runs the shared tests too (the multiplatform plugin only has jvmTest and allTests).
tasks.register("test") { dependsOn("jvmTest") }
