plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

android {
    namespace = "com.aku.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aku.launcher"
        minSdk = 23
        targetSdk = 29
        versionCode = 4
        versionName = "3.1"
        // x86_64 untuk player Intel dan emulator
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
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
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
