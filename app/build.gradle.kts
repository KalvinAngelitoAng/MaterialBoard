import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing with your own keystore, kept outside the repo (same keys as :vault, see vault/README.md):
// local.properties or environment: mb.keystore / MB_KEYSTORE, mb.storePassword, mb.keyAlias, mb.keyPassword.
val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun secret(prop: String, env: String): String? = localProps.getProperty(prop) ?: System.getenv(env)

android {
    namespace = "com.nekokeys.keyboard"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.nekokeys.keyboard"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // your release key when configured; otherwise the debug key so the optimized build installs directly
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Zero third-party dependencies on purpose: nothing that could phone home. :mbui is our own shared UI module.
dependencies {
    implementation(project(":mbui"))
}
