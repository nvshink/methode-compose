import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "dev.methode.sample.compose"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.methode.sample.compose"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-preview"
    }

    buildFeatures {
        compose = true
        buildConfig = false
        aidl = false
        shaders = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
}

kotlin {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
}

dependencies {
    implementation(project(":samples:composeApp"))
    implementation(libs.androidx.activity.compose)
}
