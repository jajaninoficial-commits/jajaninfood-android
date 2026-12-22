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

val isReleaseBuildRequested = gradle.startParameter.taskNames.any { it.endsWith("Release", ignoreCase = true) }
if (isReleaseBuildRequested && !hasProductionSigning) {
    throw GradleException("Production release signing is not configured. Refusing to create a debug-signed release APK/AAB.")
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
            // Release builds must always use the private production keystore.
            signingConfig = if (hasProductionSigning) signingConfigs.getByName("production") else signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation("com.google.firebase:firebase-messaging:25.1.3")
}
