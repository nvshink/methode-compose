pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "methode-compose"

include(":library:token-core")
include(":library:token-compose")
include(":library:document-core")
include(":library:document-compose")
include(":library:document-markdown")
include(":library:document-json")
include(":library:document-storage-file")
include(":library:document-storage-sqlite")
include(":library:collaboration-core")
include(":library:collaboration-testkit")
include(":samples:androidApp")

project(":samples:androidApp").projectDir = file("samples/androidApp/app")
