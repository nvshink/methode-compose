import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
}

kotlin {
    androidLibrary {
        namespace = "dev.methode.collaboration.testkit"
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
            api(project(":library:collaboration-core"))
            api(project(":library:document-core"))
            implementation(project(":library:document-markdown"))
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
