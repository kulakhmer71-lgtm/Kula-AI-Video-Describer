plugins {
    id("com.android.application")
}

android {
    namespace = "com.kula.aivideodescriber"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kula.aivideodescriber"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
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

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // On-device inference runtime for the Khmer ASR and OCR ONNX models.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    // Pure-Java SentencePiece tokenizer for the pinned Netra translation vocabulary.
    implementation("io.github.eix128:sentencepiece4j:1.0.2")
    // LiteRT-LM 0.19.0 is the runtime version used to validate the pinned SmolVLM2 bundle.
    // Its native inference runtime is arm64-only; the app gates VLM use on arm64 and keeps ARM32 features intact.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.0")
    testImplementation("junit:junit:4.13.2")
}
