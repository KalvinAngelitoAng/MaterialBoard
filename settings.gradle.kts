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
//   :design:tokens   palettes, tonal algorithm, springs, shapes, type scale, font: plain Kotlin, the single source
//   :design:view     Material 3 Expressive kit for Android Views (used by :board and :vault), reads tokens
//   :design:compose  Material 3 Expressive kit for Jetpack Compose (used by :archive), reads tokens
include(":design:tokens")
include(":design:view")
include(":design:compose")
