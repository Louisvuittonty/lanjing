plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.louisvuittonty.lanjing"
    compileSdk = 35
    buildFeatures { compose = true; buildConfig = true }
    defaultConfig {
        applicationId = "io.github.louisvuittonty.lanjing.android"
        minSdk = 26
        targetSdk = 35
        manifestPlaceholders["appLabel"] = "岚镜"
        versionCode = 12
        versionName = "1.0.0-b12"
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".glass12"
            manifestPlaceholders["appLabel"] = "岚镜 · 12"
        }
        release { isMinifyEnabled = false }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
