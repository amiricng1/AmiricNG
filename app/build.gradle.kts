plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ABIs packed into the app. Override with -Pabis=arm64-v8a,armeabi-v7a (used for the Play bundle).
val abis = ((project.findProperty("abis") as String?) ?: "arm64-v8a,armeabi-v7a").split(",")
// Release signing comes from env vars (set by CI). Without them the release build is signed with the debug key.
val ksPath: String? = System.getenv("KEYSTORE_PATH")
// versionCode = ((major*10000 + minor*100 + patch) * 10 + 4th number) * 1000 + run number: a newer VERSION always has a higher code than any older build,
// so Android can never refuse an update as a "downgrade". (1.2.3.1 -> 102031000+)
val verParts = rootProject.file("VERSION").readText().trim().split(".").map { it.toIntOrNull() ?: 0 }
val verCode = (((verParts.getOrElse(0) { 0 } * 10000 + verParts.getOrElse(1) { 0 } * 100 + verParts.getOrElse(2) { 0 }) * 10 + verParts.getOrElse(3) { 0 }.coerceIn(0, 9)) * 1000) +
    ((System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt() % 1000)
// -Psplit=true  ->  one APK per CPU (arm64-v8a, armeabi-v7a) + one universal APK
val splitAbi = project.hasProperty("split")

android {
    namespace = "com.amiric.vpn"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.amiric.vpn"
        minSdk = 21                      // Android 5.0+
        targetSdk = 36                   // Google Play requirement (since 2026-08-31)
        versionCode = verCode
        versionName = rootProject.file("VERSION").readText().trim()
        if (!splitAbi) ndk { abiFilters.addAll(abis) }
    }

    signingConfigs {
        if (ksPath != null) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true       // R8 removes unused Compose / library code (rules keep our JNI + Gson models)
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (ksPath != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    splits {
        abi {
            isEnable = splitAbi
            reset()
            include(*abis.toTypedArray())
            isUniversalApk = true
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true   // ZXing 3.5 uses a few Java 8 APIs that Android 5-6 lack
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true          // extract .so so the engine binaries can be executed
            keepDebugSymbols += "**/*.so"      // never strip the Go binaries
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("com.google.code.gson:gson:2.12.1")
    // QR codes: ZXing (pure Java, no Google Play services needed) for encoding / decoding, CameraX for the live scanner
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}
