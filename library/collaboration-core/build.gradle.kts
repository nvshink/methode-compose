import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
}

kotlin {
    androidLibrary {
        namespace = "dev.methode.collaboration.core"
        compileSdk = 37
        minSdk = 24
        withHostTestBuilder {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    jvm()

    sourceSets {
        commonMain.dependencies {
            api(project(":library:document-core"))
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
