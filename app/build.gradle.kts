plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.browserbro.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.browserbro.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // ---------------------------------------------------------------
    // ABI SPLITS — produce a separate APK per CPU architecture.
    //   arm64-v8a  -> modern phones (the vast majority today)
    //   armeabi-v7a -> older / low-end phones (32-bit ARM)
    // Each APK only carries the native libs for its own ABI, so the
    // resulting files are smaller. The Play Store / a split install
    // (bundle install) delivers the right one to each device.
    // ---------------------------------------------------------------
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    // Blank test app: no dependencies yet.
}
