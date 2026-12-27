plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cardashboard.tablet"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.cardashboard.tablet"
        // Android 5.0: common floor for older 1 GB tablets that still have GPS,
        // LocationManager, and a usable WebView/media stack. See README.
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Lightweight OpenStreetMap view. No Google Play Services.
    implementation("org.osmdroid:osmdroid-android:6.1.18")
}
