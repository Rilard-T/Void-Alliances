plugins {
    id("com.android.application") version "8.7.3"
    kotlin("android") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
}

android {
    namespace = "com.voidalliances.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.voidalliances.app"
        minSdk = 26
        targetSdk = 35
        // Every CI build gets a strictly higher versionCode: the workflow run
        // number only grows, so the APK always installs as an update over the
        // previous one. Local builds without CI fall back to 1.
        val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        val versionCodeValue = ciRunNumber
            ?: System.getenv("VERSION_CODE")?.toIntOrNull()
            ?: 1
        versionCode = versionCodeValue

        // The visible name carries the build number and the short commit so the
        // splash and Settings show a real change between builds.
        val gitSha = System.getenv("GIT_SHA")?.trim()?.takeIf { it.isNotEmpty() } ?: "local"
        val shortSha = if (gitSha == "local") "" else "-${gitSha.take(7)}"
        versionName = if (ciRunNumber != null) "0.1.$versionCodeValue$shortSha" else "0.1.0-local"

        // Where the app looks for the OTA asset manifest. Override per build with
        // -PotaManifestUrl=... or OTA_MANIFEST_URL, no code change required.
        val otaManifestUrl = (project.findProperty("otaManifestUrl") as String?)
            ?.takeIf { it.isNotBlank() }
            ?: System.getenv("OTA_MANIFEST_URL")?.takeIf { it.isNotBlank() }
            ?: "https://github.com/Rilard-T/Void-Alliances/releases/download/latest/ota-manifest.json"
        buildConfigField("String", "OTA_MANIFEST_URL", "\"$otaManifestUrl\"")

        // Full-APK OTA metadata (versionCode/versionName/sha256/apkUrl).
        val otaVersionUrl = (project.findProperty("otaVersionUrl") as String?)
            ?.takeIf { it.isNotBlank() }
            ?: System.getenv("OTA_VERSION_URL")?.takeIf { it.isNotBlank() }
            // Pinned tag `latest`: the same release the workflow uploads to.
            ?: "https://github.com/Rilard-T/Void-Alliances/releases/download/latest/version.json"
        buildConfigField("String", "OTA_VERSION_URL", "\"$otaVersionUrl\"")

        // [T6] DEV-меню включено в тестовых сборках и выключается для публичного
        // релиза одним флагом: gradle ... -PenableDevMenu=false
        val enableDevMenu = (project.findProperty("enableDevMenu") as String?)
            ?.toBooleanStrictOrNull()
            ?: true
        buildConfigField("boolean", "ENABLE_DEV_MENU", "$enableDevMenu")

        // [T4] Диагностика тестеров: номер сборки и короткий SHA из CI.
        val buildRun = System.getenv("GITHUB_RUN_NUMBER")?.takeIf { it.isNotBlank() }
            ?: System.getenv("VERSION_CODE")?.takeIf { it.isNotBlank() }
            ?: "local"
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        buildConfigField("String", "BUILD_RUN", "\"$buildRun\"")
    }

    // Release signing comes from the environment so the keystore never lives in
    // the repository: CI decodes it from the KEYSTORE_BASE64 secret. Without the
    // keystore (pull requests, local builds) the release variant is debug-signed
    // instead of failing.
    val releaseKeystore = System.getenv("KEYSTORE_FILE")?.let { file(it) }
    signingConfigs {
        if (releaseKeystore != null && releaseKeystore.exists()) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "voidalliances"
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // One stable key across every build, so installs upgrade in place.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets["main"].kotlin.srcDirs(
        "src/main/kotlin",
        "../src/main/kotlin"
    )

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-text")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.runtime:runtime")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
