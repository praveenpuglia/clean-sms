// Top-level build file where you can add configuration options common to all sub-projects/modules.
// Java version is set in app/build.gradle.kts (Java 21)
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
}
