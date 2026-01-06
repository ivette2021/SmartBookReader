plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-kapt")
}

android {
    namespace = "com.ihiviko.smartbookreader"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.ihiviko.smartbookreader"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    // 1. Google ML Kit - Text Recognition (Versión V2 es la buena)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.0")
    // 2. Coil (Para cargar imágenes eficientemente en Compose)
    implementation("io.coil-kt:coil-compose:2.6.0")
    // 3. Icons extended (opcional, para iconos bonitos)
    implementation("androidx.compose.material:material-icons-extended:1.6.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    val room_version = "2.6.1"
    implementation("androidx.room:room-runtime:$room_version")
    implementation("androidx.room:room-ktx:$room_version") // Para usar corrutinas
    kapt("androidx.room:room-compiler:$room_version") // Procesador de anotaciones
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.google.mlkit:translate:17.0.3")
}