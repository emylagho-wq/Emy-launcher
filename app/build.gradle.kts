plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

android {
    namespace = "com.aku.launcher"
    compileSdk = 35
    defaultConfig {
        // ID baru sejak 3.5: versi lama ditandatangan kunci sementara CI dan tak boleh dikemas kini.
        // Jangan tukar ID ini atau app/emy-launcher.keystore, nanti pengguna kena uninstall.
        applicationId = "com.emy.jazz"
        minSdk = 23
        targetSdk = 29
        versionCode = 17
        versionName = "4.4"
        // x86_64 untuk player Intel dan emulator
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    signingConfigs {
        getByName("debug") {
            storeFile = file("emy-launcher.keystore")
            storePassword = "android"
            keyAlias = "emy"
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
