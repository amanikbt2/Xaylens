plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.amanikbt1.xaylens"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.amanikbt1.xaylens"
        minSdk = 24
        targetSdk = 36
        versionCode = 27
        versionName = "1.0.0-native"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".native"
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("com.google.android.material:material:1.12.0")

    val cameraX = "1.5.1"
    implementation("androidx.camera:camera-core:${cameraX}")
    implementation("androidx.camera:camera-camera2:${cameraX}")
    implementation("androidx.camera:camera-lifecycle:${cameraX}")
    implementation("androidx.camera:camera-view:${cameraX}")
    implementation("androidx.camera:camera-video:${cameraX}")

    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mediapipe:tasks-vision:0.10.32")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
