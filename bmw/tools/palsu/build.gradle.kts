// Pengganti perkhidmatan kereta FlyAudio untuk ujian dalam emulator SAHAJA. Jangan pasang pada skrin kereta.
plugins { id("com.android.application") version "8.10.1" }
android {
    namespace = "com.flyaudio.carservice"
    compileSdk = 35
    defaultConfig { applicationId = "com.flyaudio.carservice"; minSdk = 29; targetSdk = 29; versionCode = 1; versionName = "ujian" }
}
