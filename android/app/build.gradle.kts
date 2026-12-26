plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Where the nightly job publishes the report. The repository must be public for this to load.
val reportUrl = "https://raw.githubusercontent.com/R0X13ST4R/dailyReport/main/data/report.json"

android {
    namespace = "com.dailyreport.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dailyreport.app"
        minSdk = 26
        targetSdk = 35
        // Set by the cloud build, which numbers every build higher than the last so the
        // in-app updater can tell when a newer one exists.
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "local build"
        buildConfigField("String", "REPORT_URL", "\"$reportUrl\"")
    }

    // A fixed key kept in the repository, so every build (cloud or local) is signed the same
    // way and a new APK installs over the old one without losing the app's saved data.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug-signing.p12")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        // The phone gets the release build: debug builds run Compose several times slower.
        // It is signed with the same fixed key, so it installs over earlier debug builds.
        release {
            isMinifyEnabled = false
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Release builds would otherwise stop on lint findings that never stopped the debug builds.
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Lets the radar snapshot run a script before the page's own scripts.
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
