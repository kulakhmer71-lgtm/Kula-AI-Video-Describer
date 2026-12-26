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
        versionCode = 2
        versionName = "0.1.1"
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
    testImplementation("junit:junit:4.13.2")
}
