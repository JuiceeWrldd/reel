// Solo repositorios oficiales: Google (Android) y Maven Central.
pluginManagement {
    repositories {
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    // Prohíbe que cualquier módulo añada repositorios por su cuenta.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Reel"
include(":app")
