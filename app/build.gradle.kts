plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.thesovereign.chess"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.thesovereign.chess"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0-beta"
    }
}
