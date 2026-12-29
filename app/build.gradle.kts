plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "org.y20k.voxscribe"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "org.y20k.voxscribe"
        minSdk = 29
        targetSdk = 37
        versionCode = 6
        versionName = "1.0.5"
        manifestPlaceholders["appLabel"] = "@string/app_name"

        externalNativeBuild {
            cmake {
                // Force a Release native build for every variant (incl. debug) —
                // whisper.cpp's CPU backend is unusably slow otherwise.
                arguments += "-DCMAKE_BUILD_TYPE=Release"
            }
        }
    }

    androidResources {
        // Languages listed here must also be listed in
        // /app/src/main/res/xml/locales_config.xml — the two lists are synced by hand.
        localeFilters += listOf("de", "en", "et")
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Emit one APK per ABI instead of a universal APK, so each carries only its
    // own native libs. See androidComponents below for the per-ABI versionCode.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    // stable debug signing: CI provides the keystore from the STABLE_DEBUG_KEYSTORE secret
    // (decoded into DEBUG_KEYSTORE_FILE) so consecutive debug builds stay update-compatible;
    // without the file, Gradle's default debug signing applies
    signingConfigs {
        create("stableDebug") {
            storeFile = file(System.getenv("DEBUG_KEYSTORE_FILE") ?: "stable-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "@string/app_name_debug"
            signingConfigs.findByName("stableDebug")?.takeIf { it.storeFile?.exists() == true }?.let { signingConfig = it }
        }
    }

    packaging {
        jniLibs {
            // the QNN stack dlopens libQnnHtp.so and the HTP skel libraries by absolute path —
            // they have to extract next to the app's native libs, not stay compressed in the APK
            useLegacyPackaging = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core)
    implementation(libs.androidx.preference)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.material)
    // NPU engine (optional at runtime): ONNX Runtime with the QNN execution provider +
    // the Qualcomm QNN runtime (HTP stub/skel libraries). Prebuilt arm64 natives that
    // must extract from the APK — see the packaging block below.
    implementation("com.microsoft.onnxruntime:onnxruntime-android-qnn:1.27.0")
    implementation("com.qualcomm.qti:qnn-runtime:2.48.0")
}