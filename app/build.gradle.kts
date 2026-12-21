plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

android {
    namespace = "id.jajaninfood.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.jajaninfood.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        getByName("release") {
            // Produces a signed release APK for direct installation.
            // Use a private upload key before publishing to Google Play.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
}

dependencies {
    // Firebase Messaging 25.1.3 retains minSdk 23 support.
    implementation("com.google.firebase:firebase-messaging:25.1.3")
}
