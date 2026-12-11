plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Shared Material 3 Expressive kit for Jetpack Compose apps (materialArchive): theme (colors, type, shapes, springs,
// haptics) built from :design:tokens, and the Expressive components (row groups, switch rows, connected buttons,
// slider, floating nav bar, palette swatch, spring preview). The packages stay com.materialarchive.ui.theme and
// com.materialarchive.ui.components so Archive's imports do not change (as :design:view kept com.materialboard.mbui).
android {
    namespace = "com.materialforu.design.compose"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.ui.text.ExperimentalTextApi",
        )
    }
}

dependencies {
    api(project(":design:tokens"))
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.ui.graphics)
    api(libs.compose.foundation)
    api(libs.compose.animation)
    api(libs.compose.material3)
    api(libs.compose.material.icons.extended)
}
