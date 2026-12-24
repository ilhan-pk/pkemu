plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pkemu.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.pkemu.app"
        minSdk = 26
        // targetSdk 28 is deliberate (same as Winlator/Termux): Android blocks
        // exec() of files in app storage for targetSdk >= 29 (W^X policy), which
        // would make the extracted Wine/Box64 binaries fail with EACCES.
        targetSdk = 28
        versionCode = 1
        versionName = "1.0.0"
        // arm64 = real phones/tablets; x86_64 = PC Android emulators / ChromeOS
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake {
                cppFlags("-O3 -ffast-math -fno-exceptions -fno-rtti")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    packaging {
        jniLibs { useLegacyPackaging = true }
    }
}

dependencies {
    // Only AndroidX dep is core (FileProvider for APK installs). UI is framework views.
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
}
