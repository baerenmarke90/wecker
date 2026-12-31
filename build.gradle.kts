buildscript {
    dependencies {
        // Ohne diese Zeile gälte die ältere Kotlin-Fassung, die im Android-Plugin steckt.
        classpath(libs.kotlin.gradle.plugin)
    }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
