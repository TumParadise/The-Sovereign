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
        versionCode = 9
        versionName = "1.8-beta-classic-menu"
    }

    // Keep Java and Kotlin bytecode targets aligned for GitHub Actions/JDK 17.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
