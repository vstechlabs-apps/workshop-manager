plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.vstechlabs.crewroof"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vstechlabs.crewroof" // permanent once uploaded to Play
        minSdk = 28 // ImageDecoder turns photos upright by itself
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
    }

    // The repo is public for now, so no key is in it: test builds are signed with the key Android's tools make on the build machine.
    // The Play upload key comes from repo secrets.
    signingConfigs {
        System.getenv("SIGNING_STORE_FILE")?.let { path ->
            create("play") {
                storeFile = file(path)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
        }
        // Testers get the same shrunk code as Play: small, fast, and R8 problems show up early.
        release {
            signingConfig = signingConfigs.findByName("play") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    bundle { language { enableSplit = false } } // the language is chosen in the app
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // The two languages of the app. Without this the libraries bring their texts in 80 others.
    androidResources { localeFilters += listOf("en", "ml") }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "2g"
            it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; events("started", "failed"); showStandardStreams = false }
            it.extensions.configure<JacocoTaskExtension> { isIncludeNoLocationClasses = true; excludes = listOf("jdk.internal.*") }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric) // Android itself, on the computer
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.espresso)
}
