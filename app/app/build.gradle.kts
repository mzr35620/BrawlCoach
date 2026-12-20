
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
    // Reconnaissance visuelle sur le téléphone
    implementation("com.google.ai.edge.litert:litert:2.4.1")

    // OCR existant
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Analyse des statistiques BrawlPro
    implementation("org.jsoup:jsoup:1.24.1")
}
