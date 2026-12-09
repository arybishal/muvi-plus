pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io")
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
rootProject.name = "MUVI"
include(":app")
include(":core:common")
include(":core:model")
include(":core:database")
include(":core:datastore")
include(":core:network")
include(":core:media")
include(":core:storage")
include(":core:permissions")
include(":core:notifications")
include(":core:testing")
include(":design-system:theme")
include(":design-system:backdrop")
include(":design-system:components")
include(":feature-downloader")
include(":feature-video")
include(":feature-library")
include(":feature-settings")
include(":core:data")
include(":lastwave")
include(":lastwave-usb")
