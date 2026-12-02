import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// G-29 (NFG-45, NFG-62): FAKE security test screens for the on-device measurement. Never shipped,
// never a dependency of :app. Plain Android views only, no libraries. All data on its screens is
// fictional (example.com, 0500 000 00 01, "Örnek Banka"); no real brand is imitated.
// Three APKs from one source: "guvenlik" (the fake screens), "banka" (same screens under a bank-like
// package and the label "Örnek Banka", to test the bank block) and "acilir" (an overlay from a
// different app, to test the unexpected pop-up check, G-28).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "tr.yasliasistan.testapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "tr.yasliasistan.testapp"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    flavorDimensions += "rol"
    productFlavors {
        create("guvenlik") {
            dimension = "rol"
            resValue("string", "app_name", "Güvenlik Test")
        }
        create("banka") {
            dimension = "rol"
            applicationIdSuffix = ".ornekbanka"
            resValue("string", "app_name", "Örnek Banka")
        }
        create("acilir") {
            dimension = "rol"
            applicationIdSuffix = ".acilir"
            resValue("string", "app_name", "Açılır Test")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}
