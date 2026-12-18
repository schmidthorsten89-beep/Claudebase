plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Signatur für die Release-APK kommt aus Umgebungsvariablen (GitHub-Actions-Secrets).
// Ohne sie wird mit dem Debug-Schlüssel signiert.
val keystorePath: String? = System.getenv("SIGNING_STORE_FILE")

android {
    namespace = "de.datenvolumen.widget"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.datenvolumen.widget"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "1.0." + (System.getenv("VERSION_CODE") ?: "0")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    // echte org.json-Implementierung für Unit-Tests (in Android ist sie nur ein Stub)
    testImplementation("org.json:json:20240303")
}
