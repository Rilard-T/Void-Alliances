plugins {
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
}

group = "com.voidalliances"
version = "0.1.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    // StateFlow / suspend API. These same dependencies are used by the Android module.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    testImplementation(kotlin("test-junit"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

tasks.test {
    testLogging {
        events("passed", "failed")
    }
}

tasks.register<Exec>("generateOtaManifest") {
    group = "ota"
    description = "Generate ota/ota-manifest.json from Android assets."
    commandLine(
        "python3",
        "tools/generate_ota_manifest.py",
        "--assets-dir", "androidApp/src/main/assets",
        "--output", "ota/ota-manifest.json",
        "--tag", "latest",
        "--version", "1",
        "--revision", "2026-12-03",
    )
}
