plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.flowmotion"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.flowmotion.wallpaper"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildFeatures { buildConfig = true }

    sourceSets["main"].jniLibs.srcDir("src/main/jniLibs")
}
