pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        // Optional official Google-hosted Central mirror for CI when shared
        // egress throttles the three instrumentation dependencies.
        if (System.getenv("MEL_USE_CENTRAL_MIRROR") == "true") {
            maven {
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
                content {
                    includeGroup("com.google.errorprone")
                    includeGroup("org.hamcrest")
                    includeGroup("org.jetbrains.kotlinx")
                }
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "Mel"
include(":app")
