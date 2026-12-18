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
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")
}
