import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: the same key as materialBoard and materialVault, kept outside the repo. Values come from
// local.properties or the environment, never from a committed file:
//   mb.keystore=/path/to/release.jks  mb.storePassword=…  mb.keyAlias=…  mb.keyPassword=…
//   (or MB_KEYSTORE, MB_STORE_PASSWORD, MB_KEY_ALIAS, MB_KEY_PASSWORD). Without them the release build uses the debug key.
val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun secret(prop: String, env: String): String? = localProps.getProperty(prop) ?: System.getenv(env)

android {
    namespace = "com.materialarchive"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.materialarchive"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        val ks = secret("mb.keystore", "MB_KEYSTORE")
        if (ks != null) create("release") {
            storeFile = file(ks)
            storePassword = secret("mb.storePassword", "MB_STORE_PASSWORD")
            keyAlias = secret("mb.keyAlias", "MB_KEY_ALIAS")
            keyPassword = secret("mb.keyPassword", "MB_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // your release key when configured; otherwise the debug key so the optimized build installs directly
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }
}

// Opt-in API eksperimental sekali untuk seluruh modul (bukan @OptIn per file).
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

// Versions: gradle/libs.versions.toml. Compose, Material 3 and the icons come in through :design:compose.
dependencies {
    implementation(project(":design:compose"))
    implementation(libs.graphics.shapes)

    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
}
