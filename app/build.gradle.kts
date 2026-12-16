plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.videoeditor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.videoeditor"
        minSdk = 26
        targetSdk = 35
        // Each GitHub build gets a higher number, so a new APK always counts as an update.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.1.0"
    }

    // One fixed signing key for every build. Without it, each GitHub build is signed with a new
    // random key and Android refuses to install it over the old app ("App not installed").
    // The build still works if the file is missing (it then uses the default debug key).
    val sharedKeystore = file("debug.keystore")
    if (sharedKeystore.exists()) {
        signingConfigs {
            getByName("debug") {
                storeFile = sharedKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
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
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.kotlinx.coroutines.android)

    // Thumbnails for video files
    implementation(libs.coil.compose)
    implementation(libs.coil.video)

    // Media3: declared now, used from feature 2 onwards
    implementation(libs.media3.common)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)

    // Media3 effect APIs expose Guava types (ImmutableList)
    implementation(libs.guava)

    testImplementation(libs.junit)
}
