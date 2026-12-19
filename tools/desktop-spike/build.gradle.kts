plugins {
    kotlin("jvm") version "2.5.0"
    application
}

kotlin { jvmToolchain(25) }

val os = System.getProperty("os.name").lowercase()
val javacppPlatform = when {
    os.startsWith("windows") -> "windows-x86_64"
    os.startsWith("mac") -> "macosx-arm64"
    else -> "linux-x86_64"
}

dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.20.1")
    implementation("org.bytedeco:tesseract:5.5.3-1.5.14")
    implementation("org.bytedeco:tesseract:5.5.3-1.5.14:$javacppPlatform")
    implementation("org.bytedeco:leptonica:1.87.0-1.5.14:$javacppPlatform")
    implementation("org.bytedeco:javacpp:1.5.14:$javacppPlatform")
}

application {
    mainClass.set("SpikeKt")
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "-Xmx6g")
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir
    standardInput = System.`in`
}
