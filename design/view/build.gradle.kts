plugins {
    id("com.android.library")
}

// Shared Material 3 Expressive kit for the View-based apps (materialBoard, materialVault): colors, springs, widgets,
// font, icons. The package name stays com.materialboard.mbui so no import changes.
android {
    namespace = "com.materialboard.mbui"
    compileSdk = 37
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Zero third-party dependencies, like the apps that use it.
dependencies { }
