pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        google()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "methode-compose"

include(":library:methode-editor-core")
include(":library:methode-editor-format-json")
include(":library:methode-editor-format-text")
include(":library:methode-editor-format-markdown")
include(":library:methode-editor-testing")
include(":library:methode-editor-compose")
include(":samples:composeApp")
include(":samples:androidApp")
