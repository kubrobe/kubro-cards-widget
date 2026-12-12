import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.kubrobe.kubrocards"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kubrobe.kubrocards"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // Optional: put kubro.syncUrl and kubro.appKey in local.properties (never committed)
        // so the app comes already connected and you don't have to paste anything on the phone.
        val local = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        fun quoted(v: String?) = "\"" + (v ?: "").replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        buildConfigField("String", "SYNC_URL", quoted(local.getProperty("kubro.syncUrl")))
        buildConfigField("String", "APP_KEY", quoted(local.getProperty("kubro.appKey")))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with the debug key so "Build APK" gives an installable file without extra setup.
            signingConfig = signingConfigs.getByName("debug")
        }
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
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")

    // home-screen widget
    implementation("androidx.glance:glance-appwidget:1.1.1")
    // background sync
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // talking to the Kubro Cards web app
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
