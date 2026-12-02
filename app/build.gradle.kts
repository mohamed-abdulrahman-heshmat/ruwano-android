plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.gitlab.arturbosch.detekt")
    id("org.jlleitschuh.gradle.ktlint")
}

val releaseStoreFile = providers.environmentVariable("RUWANO_UPLOAD_STORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("RUWANO_UPLOAD_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("RUWANO_UPLOAD_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("RUWANO_UPLOAD_KEY_PASSWORD").orNull
val releaseSigningConfigured = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

// A release build for testing on a phone only, never for Google Play: the same R8 and resource shrinking as the
// store build, signed with a throwaway key kept outside the repository. It is used only when asked for by name:
//   ./gradlew :app:assembleRelease -Pruwano.testOnlyKeystore=<file> -Pruwano.testOnlyPassword=<password> -Pruwano.testOnlyAlias=<alias>
// The version name then ends in "-TEST-ONLY", and bundleRelease (the Play upload) refuses to run.
val testOnlyKeystore = providers.gradleProperty("ruwano.testOnlyKeystore").orNull
val testOnlyPassword = providers.gradleProperty("ruwano.testOnlyPassword").orNull
val testOnlyAlias = providers.gradleProperty("ruwano.testOnlyAlias").orNull
val testOnlySigning = !testOnlyKeystore.isNullOrBlank()

android {
    namespace = "com.ruwano.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ruwano.launcher"
        minSdk = 26
        targetSdk = 36
        versionCode = 22
        versionName = "0.6.14"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // MediaPipe ships native code per CPU (about 20 MB for x86 alone). Phones use ARM, so only ARM is kept;
        // an x86 emulator needs an ARM system image to run this build.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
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
        if (testOnlySigning) {
            create("testOnly") {
                storeFile = file(testOnlyKeystore!!)
                storePassword = testOnlyPassword
                keyAlias = testOnlyAlias
                keyPassword = testOnlyPassword
            }
        } else if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword!!
                keyAlias = releaseKeyAlias!!
                keyPassword = releaseKeyPassword!!
            }
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // R8 shrinks and obfuscates the code and drops unused resources. Keep rules: proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Never the debug key and never a silent fallback: without one of the two, the release tasks fail
            // (verifyReleaseSigning below).
            if (testOnlySigning) {
                signingConfig = signingConfigs.getByName("testOnly")
                versionNameSuffix = "-TEST-ONLY"
            } else if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    // The people models must stay uncompressed so MediaPipe can map them straight from the APK.
    androidResources {
        noCompress += listOf("tflite", "onnx")
        // Ruwano is written in English and Arabic (res/xml/locales_config.xml). The libraries bring their own
        // texts in some 80 more languages, which only made the app larger and let a library's text show in a third
        // language next to Ruwano's own.
        localeFilters += listOf("en", "ar")
    }
    // Compress native code in the APK (smaller download; Android unpacks it once at install).
    packaging {
        jniLibs.useLegacyPackaging = true
    }
    testOptions {
        // Robolectric renders the design screenshots (DesignShots) with the app's own resources and fonts.
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        // Phones only: the people models ship ARM code, so there is no x86_64 build for ChromeOS.
        disable += "ChromeOsAbiSupport"
        checkReleaseBuilds = true
        abortOnError = true
    }
}

// Design screenshots: `./gradlew :app:testDebugUnitTest --tests '*DesignShots*' -Pruwano.shots=true` renders the main
// screens into app/build/design-shots (the Design screenshots workflow publishes them). Skipped in every other run.
tasks.withType<Test>().configureEach {
    systemProperty("ruwano.shots", providers.gradleProperty("ruwano.shots").orElse("false").get())
    systemProperty("ruwano.shotsDir", layout.buildDirectory.dir("design-shots").get().asFile.absolutePath)
}

// Static checks. `./gradlew detekt ktlintCheck` must stay green; rules are in config/detekt.yml and .editorconfig.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}

ktlint {
    android.set(true)
    filter { exclude { it.file.path.contains("build") } }
}

// Nothing about the use of Ruwano leaves the phone. MediaPipe's usage reporting is switched off in the manifest;
// this fails the build if a library update brings the sending parts back.
androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        val check = tasks.register("verify${name}NoTelemetry") {
            group = "verification"
            inputs.file(manifest)
            doLast {
                val found = Regex("""com\.google\.(android\.datatransport|firebase|android\.gms)[A-Za-z0-9_.]*""")
                    .findAll(manifest.get().asFile.readText()).map { it.value }.toSet()
                if (found.isNotEmpty()) {
                    throw GradleException("The merged manifest declares parts that send data off the phone: $found")
                }
            }
        }
        tasks.matching { it.name == "assemble$name" || it.name == "bundle$name" }.configureEach { dependsOn(check) }
    }
}

val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    group = "verification"
    doLast {
        if (testOnlySigning) {
            // The task graph, not the typed names: an abbreviation (gradlew bR) or an IDE run also builds a bundle.
            val forPlay = gradle.taskGraph.allTasks.any { it.name.startsWith("bundle") }
            if (forPlay) {
                throw GradleException("ruwano.testOnlyKeystore is for a test APK only. A bundle for Google Play must be signed with the upload key.")
            }
            if (testOnlyPassword.isNullOrBlank() || testOnlyAlias.isNullOrBlank() || !file(testOnlyKeystore!!).isFile) {
                throw GradleException("Test-only signing needs ruwano.testOnlyKeystore (an existing file), ruwano.testOnlyPassword and ruwano.testOnlyAlias.")
            }
            logger.warn("TEST ONLY: this release build is signed with a throwaway key. Not for Google Play.")
            return@doLast
        }
        if (!releaseSigningConfigured) {
            throw GradleException(
                "Release signing is not configured. Set RUWANO_UPLOAD_STORE_FILE, RUWANO_UPLOAD_STORE_PASSWORD, RUWANO_UPLOAD_KEY_ALIAS, and RUWANO_UPLOAD_KEY_PASSWORD. Never use app/debug.keystore for release."
            )
        }
        if (!file(releaseStoreFile!!).isFile) {
            throw GradleException("RUWANO_UPLOAD_STORE_FILE does not point to an existing keystore file.")
        }
    }
}

tasks.configureEach {
    if (name == "bundleRelease" || name == "assembleRelease") {
        dependsOn(verifyReleaseSigning)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    // Material icons-core only: back arrow, Settings, Call. The one camera icon is copied into RuwanoIcons.kt.
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.17.0")
    // Installs the baseline profiles that MediaPipe, Compose and the other libraries ship, also for APKs installed
    // outside Play. Faster start and smoother scrolling without any code of our own.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // On-device face and person models for "Cover people on screen" (Apache 2.0).
    // Pinned at 0.10.29 on purpose: 0.10.35 crashed in native code (SIGSEGV in its "drishti" thread) on the
    // Android 14 emulator, in debug and release builds alike. 0.10.29 is the first checked version whose
    // arm64 library supports 16 KB pages. Do not raise it without a run on a real arm64 phone.
    implementation("com.google.mediapipe:tasks-vision:0.10.29")
    // Runs the explicit-picture model ("Cover people on screen"). LiteRT is TensorFlow Lite's successor; its
    // native code supports 16 KB memory pages, which Google Play requires.
    implementation("com.google.ai.edge.litert:litert:1.4.2")
    // Runs CLIP, which judges women and men ("Cover people on screen"): the same model as Ruwano for Windows.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.22.0")

    // MediaPipe brings old versions of these two with known weaknesses (CVE-2023-2976, CVE-2020-8908,
    // CVE-2024-7254). Ruwano does not use the weak parts, but the fixed versions cost nothing.
    constraints {
        implementation("com.google.guava:guava:33.8.0-android")
        implementation("com.google.protobuf:protobuf-javalite:4.28.2")
    }

    testImplementation("junit:junit:4.13.2")
    // Design screenshots only (DesignShots): Compose rendered by Robolectric's native graphics, no device needed.
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")

    // The BOM must be applied to the device-test classpath too; without it these two had no version and
    // the device tests never built. The test manifest belongs to the debug app, where the test activity runs.
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test:rules:1.5.0")
}
