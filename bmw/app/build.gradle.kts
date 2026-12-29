plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

android {
    namespace = "com.aku.bmw"
    compileSdk = 35
    defaultConfig {
        // App berasingan daripada launcher Jazz: boleh dipasang serentak pada player yang sama.
        // Jangan tukar ID ini atau app/bmw-launcher.keystore, nanti kena uninstall sebelum update.
        applicationId = "com.emy.bmw"
        minSdk = 23
        targetSdk = 29
        versionCode = 10
        versionName = "1.9"
        // x86_64 untuk player Intel dan emulator
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    signingConfigs {
        getByName("debug") {
            storeFile = file("bmw-launcher.keystore")
            storePassword = "android"
            keyAlias = "bmw"
            keyPassword = "android"
        }
    }
    androidResources { noCompress += "dat" }   // tempat.dat dibaca terus dari APK
    packaging { jniLibs.useLegacyPackaging = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    // Enjin lukisan peta (sumber terbuka). Versi OpenGL supaya serasi dengan player lama.
    implementation("org.maplibre.gl:android-sdk-opengl:13.8.1")
    // Kod QR untuk menyambung phone
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
