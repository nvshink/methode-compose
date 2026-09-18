@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform") version "2.4.0"
    id("com.android.kotlin.multiplatform.library") version "9.2.1"
    id("org.jetbrains.compose") version "1.11.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0"
}

val versionUnderTest = providers.gradleProperty("methodeVersion").orElse("0.1.0-preview")

kotlin {
    androidLibrary {
        namespace = "dev.methode.release.consumer"
        compileSdk = 37
        minSdk = 24
        withHostTestBuilder {}
        compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
    }
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
    }
    iosArm64()
    wasmJs { browser() }

    sourceSets {
        commonMain.dependencies {
            implementation("dev.methode:methode-editor-core:${versionUnderTest.get()}")
            implementation("dev.methode:methode-editor-compose:${versionUnderTest.get()}")
            implementation("dev.methode:methode-editor-format-json:${versionUnderTest.get()}")
            implementation("dev.methode:methode-editor-format-text:${versionUnderTest.get()}")
            implementation(compose.runtime)
        }
    }
}

tasks.register("externalConsumerSmoke") {
    dependsOn(
        "compileAndroidMain",
        "compileKotlinJvm",
        "compileKotlinIosArm64",
        "compileKotlinWasmJs",
    )
}
