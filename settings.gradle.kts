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
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "byrdman"

// :core is the whole game with no Android in it: rules, physics, level generator,
// autopilot and replays. Tests play it headless. :engine is what both apps share on top of it
// (menus, saves, art, input; Kotlin Multiplatform, no Android). :androidApp draws it and reads touches.
include(":core", ":engine", ":androidApp")
