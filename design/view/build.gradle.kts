plugins {
    id("com.android.library")
}

// Shared Material 3 Expressive kit for the View-based apps (materialBoard, materialVault): widgets, font, icons, and
// the View side of the tokens in :design:tokens (KbTheme, Motion, Spring). The package name stays com.materialboard.mbui so no import changes.
android {
    namespace = "com.materialboard.mbui"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Zero third-party dependencies, like the apps that use it. Colors, springs, shapes and type come from :design:tokens.
dependencies {
    api(project(":design:tokens"))
}
