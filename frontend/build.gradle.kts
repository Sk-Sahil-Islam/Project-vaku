// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false

    // KSP 2.3.x versions are no longer tied to the Kotlin version. 2.3.10+ is needed for Kotlin 2.4.0.
    id("com.google.devtools.ksp") version "2.3.11" apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
}