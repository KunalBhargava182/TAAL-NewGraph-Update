pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "TAAL SDK"
include(":taal-core")
include(":taal-ui-kit")
include(":app")
include(":lungs-app")
include(":visualizertaal-app")
include(":taal-segmentation-core")
include(":taal-segmentation")
include(":stemz-app")
// TAAL v3 SDK (drop-in upgrade of the March 21, 2026 taal-core / taal-ui-kit). Standalone:
// the in-repo apps keep using :taal-core / :taal-ui-kit.
include(":taal-v3-core")
include(":taal-v3-ui-kit")
