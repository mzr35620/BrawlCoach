
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.brawlcoach"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.brawlcoach"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Analyse HTML pour les statistiques BrawlPro
    implementation("org.jsoup:jsoup:1.24.1")
}
