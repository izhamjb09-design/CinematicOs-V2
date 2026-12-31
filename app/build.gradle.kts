plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.cinematic.os"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.cinematic.os"
        minSdk = 29; targetSdk = 34; versionCode = 123; versionName = "2.13.1"
        // The speech library is large, so only the kind of processor that tablets and phones have; the test machine asks for its own
        ndk { abiFilters += if (project.hasProperty("x86")) listOf("x86_64") else listOf("arm64-v8a") }
    }
    // One fixed test key, so a new build installs over the old one
    signingConfigs.getByName("debug") {
        storeFile = file("debug.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android"
    }
    // The version for the tablet: compiled and optimised, several times faster than a debug build, with the same key
    buildTypes.getByName("release") {
        signingConfig = signingConfigs.getByName("debug")
        isMinifyEnabled = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro")
    }
    lint { checkReleaseBuilds = false }
    buildFeatures { compose = true }
    androidResources { noCompress += "onnx" }
    packaging { jniLibs { excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    // Has Android compile the launcher ahead of time, so that lists do not have to be translated while they scroll
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
    // Speech recognition inside the app, fetched and checked by .github/voice.sh
    implementation(files("libs/sherpa-onnx.aar"))
}
