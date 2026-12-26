plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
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
        versionCode = 12
        versionName = "0.1.11"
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
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.guava:guava:31.0.1-android")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")

    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.2.20")

    testImplementation("junit:junit:4.13.2")
}
