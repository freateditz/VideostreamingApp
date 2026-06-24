plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

// Load secrets from local.properties (never commit real values).
import java.util.Properties

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val jellyfinBaseUrl: String = localProperties.getProperty("JELLYFIN_BASE_URL", "https://jellyfin.techdome.online")
val jellyfinApiKey: String = localProperties.getProperty("JELLYFIN_API_KEY", "")
val jellyfinUsername: String = localProperties.getProperty("JELLYFIN_USERNAME", "")
val jellyfinPassword: String = localProperties.getProperty("JELLYFIN_PASSWORD", "")

println("[JELLYFIN_GRADLE] baseUrl='$jellyfinBaseUrl' username='$jellyfinUsername' passwordLen=${jellyfinPassword.length} apiKeyLen=${jellyfinApiKey.length}")

android {
    namespace = "com.example.videostreamingapp"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.videostreamingapp"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Surfaced via BuildConfig so source code never hardcodes the key.
        buildConfigField("String", "JELLYFIN_BASE_URL", "\"$jellyfinBaseUrl\"")
        buildConfigField("String", "JELLYFIN_API_KEY", "\"$jellyfinApiKey\"")
        buildConfigField("String", "JELLYFIN_USERNAME", "\"$jellyfinUsername\"")
        buildConfigField("String", "JELLYFIN_PASSWORD", "\"$jellyfinPassword\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.coil.compose)
    implementation(libs.accompanist.swiperefresh)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.exoplayer.hls)
    // Networking — Jellyfin REST API
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.gson)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}