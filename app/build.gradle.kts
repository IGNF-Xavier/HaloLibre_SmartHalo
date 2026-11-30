import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Clé de signature personnelle, hors du dépôt : voir docs/COMPILER.md.
val signingFile = rootProject.file("signature/signature.properties")
val signing = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use { load(it) } }

// -PsansAlertes : APK sans accès aux notifications (voir docs/COMPILER.md).
val phoneAlerts = !providers.gradleProperty("sansAlertes").isPresent

android {
    namespace = "org.halolibre.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.halolibre.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = if (phoneAlerts) "0.2.0" else "0.2.0-sans-alertes"
        buildConfigField("boolean", "PHONE_ALERTS", "$phoneAlerts")
        // Processeurs des téléphones ; retirez ce filtre pour un émulateur x86.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    if (!phoneAlerts) sourceSets.getByName("release").manifest.srcFile("src/sansAlertes/AndroidManifest.xml")

    signingConfigs {
        if (signingFile.exists()) create("perso") {
            storeFile = signingFile.resolveSibling(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("perso") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Les tests d'écran écrivent leurs images dans build/captures.
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    val compose = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(compose)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("org.maplibre.gl:android-sdk:13.8.0")

    testImplementation(compose)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.52.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.52.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
