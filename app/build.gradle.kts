plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.inboundguard"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.inboundguard"
        minSdk = 26        // Android 8.0 and newer, so it covers every Android 11+ PDA and older ones too
        targetSdk = 34
        versionCode = 1
        versionName = "0.1-pilot"
    }

    buildTypes {
        release {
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

    lint {
        abortOnError = false
    }
}
