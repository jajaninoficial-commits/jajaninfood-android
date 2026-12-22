plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

val releaseStorePath = System.getenv("JAJANIN_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("JAJANIN_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("JAJANIN_KEY_ALIAS")
val releaseKeyPassword = System.getenv("JAJANIN_KEY_PASSWORD")
val hasProductionSigning = !releaseStorePath.isNullOrBlank()
    && !releaseStorePassword.isNullOrBlank()
    && !releaseKeyAlias.isNullOrBlank()
    && !releaseKeyPassword.isNullOrBlank()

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

    signingConfigs {
        if (hasProductionSigning) {
            create("production") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            // Production signing is enabled only when all private keystore inputs are
            // provided by the CI environment. Debug signing is a development fallback.
            signingConfig = if (hasProductionSigning) {
                signingConfigs.getByName("production")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation("com.google.firebase:firebase-messaging:25.1.3")
}
