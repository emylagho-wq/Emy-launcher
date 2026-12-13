plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "com.aku.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aku.launcher"
        minSdk = 23
        targetSdk = 29
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0"
    }
    // kunci tetap supaya APK baru boleh dipasang terus atas APK lama
    signingConfigs {
        getByName("debug") {
            storeFile = file("kunci-debug.jks")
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
