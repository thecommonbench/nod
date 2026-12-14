plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.nod"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "app.nod"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "1.1"
        // Without these, Nod never goes online: it uses the content it ships with and has no scam list.
        buildConfigField("String", "SERVER", "\"${providers.gradleProperty("nod.server").getOrElse("")}\"")
        buildConfigField("String", "SERVER_KEY", "\"${providers.gradleProperty("nod.key").getOrElse("")}\"")
        buildConfigField("boolean", "SANDBOX", "false")
    }
    // Play would otherwise leave Tamil out on phones set to another language, and Nod can switch by itself.
    bundle { language { enableSplit = false } }
    buildFeatures { buildConfig = true }
    // The same file the server sends out, so both start from one source.
    sourceSets["main"].assets.directories.add("../content")
    // Pretend calls, for trying the call screens. The public Nod is built without them.
    for (test in listOf("debug", "sandbox")) sourceSets.maybeCreate(test).kotlin.directories.add("src/pretend/kotlin")
    buildTypes {
        // Nod dev, for trying changes with real calls. It has its own ID so it can sit beside the public Nod.
        debug { applicationIdSuffix = ".dev" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // A second app full of made-up people and calls, for judging speed. Optimised like a release, so what it shows is real.
        create("sandbox") {
            initWith(getByName("release"))
            applicationIdSuffix = ".sandbox"
            signingConfig = signingConfigs["debug"]
            buildConfigField("boolean", "SANDBOX", "true")
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.material3)
    implementation(libs.activity.compose)
    implementation(libs.core)
    implementation(libs.phone.numbers)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    // Android provides this at run time, but plain unit tests only get empty stubs.
    testImplementation(libs.json)
}
