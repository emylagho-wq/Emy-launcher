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
    // Dua versi: "penuh" (dengan penjaga butang Home) dan "ringan" (tanpa servis kebolehcapaian,
    // supaya tidak disekat Google Play Protect pada TV yang ketat). Pakej dan tandatangan sama.
    flavorDimensions += "jenis"
    productFlavors {
        create("penuh") { dimension = "jenis" }
        create("ringan") {
            dimension = "jenis"
            versionNameSuffix = "-ringan"
        }
    }
    // Kunci tandatangan tetap (debug, bukan rahsia) supaya setiap APK dari GitHub boleh
    // dipasang terus di atas versi sebelumnya. Tanpanya setiap binaan dapat kunci berbeza.
    signingConfigs {
        getByName("debug") {
            storeFile = file("emy-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
