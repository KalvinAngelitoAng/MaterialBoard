import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing: your own keystore, kept outside the repo. Values come from local.properties or the environment,
// never from a committed file:  mb.keystore=/path/to/release.jks  mb.storePassword=…  mb.keyAlias=…  mb.keyPassword=…
// (or MB_KEYSTORE, MB_STORE_PASSWORD, MB_KEY_ALIAS, MB_KEY_PASSWORD). Without them the release build uses the debug key.
val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun secret(prop: String, env: String): String? = localProps.getProperty(prop) ?: System.getenv(env)

android {
    namespace = "com.materialvault"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.materialvault"
        minSdk = 30          // inline suggestions, BiometricPrompt authenticators, Keystore auth parameters
        targetSdk = 34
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// No third-party dependencies (plan: decision B for inline chips keeps androidx out). :mbui is our shared UI module.
dependencies {
    implementation(project(":mbui"))
}
