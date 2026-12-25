plugins {
    id("com.android.application")
}

android {\n    buildFeatures {\n        buildConfig = true\n    }\n
    namespace = "com.kula.dubbing"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kula.dubbing"\n        buildConfigField("String", "KULA_FUNCTIONS_BASE_URL", "\\\"${providers.gradleProperty("KULA_FUNCTIONS_BASE_URL").orElse("").get()}\\\"")
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
