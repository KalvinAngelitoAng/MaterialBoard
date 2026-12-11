plugins {
    id("com.android.library")
}

// The single source of the material design language: palettes and their names, the tonal algorithm, springs per kind
// of animation, corner radii, the type scale and the font. Plain Kotlin only (no android.*, no androidx, no library),
// so :design:view (Android Views), :design:compose (Jetpack Compose) and the JVM tests all read the same numbers.
android {
    namespace = "com.materialforu.design.tokens"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { }
