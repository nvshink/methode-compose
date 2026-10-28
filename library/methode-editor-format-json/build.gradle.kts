@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.dokka)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.multiplatform.library)
}

kotlin {
    android {
        namespace = "dev.methode.editor.format.json"
        compileSdk = 37
        minSdk = 24
        withHostTestBuilder {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    iosX64()
    iosArm64()
    iosSimulatorArm64()
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
    }
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":library:methode-editor-core"))
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
