buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // LiteRT-LM 0.19.0 publishes Kotlin 2.4 metadata; AGP 9 built-in Kotlin
        // needs this explicit higher KGP version to compile against that API.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.10")
    }
}

plugins {
    id("com.android.application") version "9.4.0" apply false
}
