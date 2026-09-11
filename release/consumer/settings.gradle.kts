import org.gradle.api.initialization.resolve.RepositoriesMode

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        providers.gradleProperty("releaseRepo").orNull?.let { repository ->
            maven { url = uri(repository) }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "methode-release-consumer"
