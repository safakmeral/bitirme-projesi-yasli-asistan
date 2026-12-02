pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Only modules may not declare their own repositories (keeps the source list auditable).
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "YasliAsistan"

include(":core", ":speech", ":app")
// G-29: fake security test screens for the on-device measurement (never shipped).
include(":testapp")
