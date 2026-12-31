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
rootProject.name = "wecker"
include(":app")

// Die Optik liegt als Git-Untermodul in optik/.
check(file("optik/optik/build.gradle.kts").exists()) { "Der Ordner optik/ ist leer. Einmal ausführen: git submodule update --init" }
include(":optik")
project(":optik").projectDir = file("optik/optik")
