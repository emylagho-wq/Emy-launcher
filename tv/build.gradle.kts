plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.emy.tv"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.emy.tv"
        minSdk = 26
        targetSdk = 34
        // Nombor versi naik setiap kali GitHub membina APK, supaya TV sentiasa menggantikan versi lama
        val binaan = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = 100 + binaan
        versionName = "2.$binaan"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
