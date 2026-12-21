plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.nutbot.auto"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.nutbot.auto"
        minSdk = 30          // takeScreenshot() Android 11+ me hi milta hai
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
