plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

// Shared Material 3 Expressive kit for materialBoard and materialVault: colors, springs, widgets, font, icons.
android {
    namespace = "com.materialboard.mbui"
    compileSdk = 34
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Zero third-party dependencies, like the apps that use it.
dependencies { }
