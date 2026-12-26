plugins {
    id("com.android.application")
}

val cloudFunctionsBaseUrl = providers.gradleProperty("KULA_FUNCTIONS_BASE_URL").orElse("").get()

android {
    buildFeatures {
        buildConfig = true
    }

    namespace = "com.kula.dubbing"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kula.dubbing"
        buildConfigField("String", "KULA_FUNCTIONS_BASE_URL", "\"$cloudFunctionsBaseUrl\"")
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.1.10"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    ndkVersion = "27.2.12479018"

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}


dependencies {
    // Firebase SDKs are staged now; project-specific google-services.json is
    // added only after the Firebase project and Android app are registered.
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    releaseImplementation("com.google.firebase:firebase-appcheck-playintegrity")

    // Offline speaker segmentation + embedding/clustering. Model files are
    // downloaded separately on demand; they are not bundled in the APK.
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.2.20")

    testImplementation("junit:junit:4.13.2")
}
