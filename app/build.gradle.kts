import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Firebase hanya diaktifkan jika google-services.json disediakan.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun buildConfigString(value: String): String {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

android {
    namespace = "com.example.julang"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.julang"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val geminiKey = localProps.getProperty("GEMINI_API_KEY", "")
        val geminiModel = localProps.getProperty("GEMINI_MODEL", "gemini-3.5-flash-lite")
        buildConfigField("String", "GEMINI_API_KEY", buildConfigString(geminiKey))
        buildConfigField("String", "GEMINI_MODEL", buildConfigString(geminiModel))
    }

    buildTypes {
        release {
            // Jangan pernah menyertakan GEMINI_API_KEY dari local.properties ke dalam build release ([B017], [SEC009]).
            buildConfigField("String", "GEMINI_API_KEY", "\"\"")
            optimization {
                enable = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
            excludes += "META-INF/AL2.0"
            excludes += "META-INF/LGPL2.1"
        }
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.fragment)

    // Peta 3D gratis: MapLibre + OpenFreeMap (tanpa API key)
    implementation(libs.maplibre.android)

    // Kamera sensor
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // GPS
    implementation(libs.play.services.location)

    // AI on-device fallback
    implementation(libs.mlkit.image.labeling)

    // Foto & JSON
    implementation(libs.androidx.exifinterface)
    implementation(libs.gson)

    // Diskusi online opsional
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.database)
    implementation(libs.firebase.auth)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
