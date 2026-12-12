// AGP bundles its own Kotlin; pinning it here keeps it equal to the Compose compiler's version.
buildscript {
    dependencies { classpath(libs.kotlin.gradle) }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
