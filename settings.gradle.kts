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

val fdroid = providers.gradleProperty("fdroid").orNull?.trim()?.lowercase()
if (fdroid == null || fdroid in setOf("false", "0", "no")) {
    apply(from = "gradle/geckoview-repository.settings.gradle.kts")
}

rootProject.name = "WebToApp"
include(":app")
include(":shell")
include(":clone-host")
project(":clone-host").projectDir = file("app/clone-host")

if (providers.gradleProperty("uiBenchmark").orNull == "true") {
    include(":benchmark")
}
