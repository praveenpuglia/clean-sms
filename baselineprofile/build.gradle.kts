plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.praveenpuglia.cleansms.baselineprofile"
    compileSdk {
        // Compose 1.13 (BOM 2026.12) needs the 37.1 platform
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 33
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    targetProjectPath = ":app"
}

// Runs on the connected emulator: pin it with ANDROID_SERIAL (scripts/baseline-profile.sh does)
baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
