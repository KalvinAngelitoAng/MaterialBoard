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

rootProject.name = "materialForU"

// Apps of the material ecosystem. applicationIds never change, or users would lose their data:
//   :board    materialBoard    com.nekokeys.keyboard   keyboard, zero dependencies, no INTERNET
//   :vault    materialVault    com.materialvault       password manager, zero dependencies, no INTERNET
//   :archive  materialArchive  com.materialarchive     AO3 reader, Jetpack Compose
include(":board")
include(":vault")
include(":archive")

// Shared design system.
//   :design:view  Material 3 Expressive kit for Android Views (used by :board and :vault)
include(":design:view")
