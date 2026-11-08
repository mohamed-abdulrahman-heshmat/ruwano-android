plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ruwano.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ruwano.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        // Committed on purpose: without a fixed debug key, every build machine (including
        // ephemeral CI/build-pipeline runs with no persisted ~/.android) gets its own random
        // debug.keystore, so each new build has a different signature than whatever is already
        // installed on a test device. Android then silently refuses to install the "update"
        // (a generic "The app wasn't installed" with no reason shown). Pinning the debug key
        // here makes every build byte-identical in signature, so installs-over always work.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    // The core Material icon set (not -extended: that pulls in thousands of unused icons and
    // several MB). AutoMirrored.Filled.ArrowBack lives here and mirrors itself in RTL for free,
    // replacing the hand-text "Back"/"رجوع" buttons that had no real back-arrow glyph at all.
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    testImplementation("junit:junit:4.13.2")
}
