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

    signingConfigs {
        create("release") {
            val storePath = System.getenv("KEYSTORE_FILE")
            if (storePath != null) {
                storeFile = file(storePath)
            }
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Firebase Messaging 25.1.3 retains minSdk 23 support.
    // Firebase Messaging 26.x requires API 24 and would exclude Android 6 devices.
    implementation("com.google.firebase:firebase-messaging:25.1.3")
}
