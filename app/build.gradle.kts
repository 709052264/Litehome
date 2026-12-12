plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.lite.launcher"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.lite.launcher"
        minSdk = 29
        targetSdk = 35
        versionCode = 27
        versionName = "0.25"
    }
    // One fixed signing key for every build, so an update installs over the old version and keeps all settings.
    signingConfigs {
        create("lite") {
            storeFile = file("lite-home.keystore"); storePassword = "litehome123"; keyAlias = "litehome"; keyPassword = "litehome123"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("lite") }
        release {
            signingConfig = signingConfigs.getByName("lite")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
