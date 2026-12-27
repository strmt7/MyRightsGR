plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "gr.myrights.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "gr.myrights.app"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0-alpha"
    }

    // All supported languages must be switchable offline after a Play install.
    bundle { language { enableSplit = false } }

    androidResources {
        localeFilters += listOf("el", "en", "sq", "ro", "bg", "sr", "tr")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Release signing MUST be configured via environment / local offline keystore,
            // never committed to Git.
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkDependencies = true
        checkTestSources = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES"
            )
        }
    }
}

dependencies {
    // Optional on-device topic evaluation. No model or runtime in release.
    debugImplementation(libs.litertlm.android)
    constraints {
        add("debugImplementation", "com.google.guava:guava:33.8.0-android") {
            because("Use patched Android Guava for the optional debug-only LiteRT runtime")
        }
    }
    implementation(project(":packages:domain"))
    implementation(project(":packages:rules"))
    implementation(project(":packages:retrieval"))
    implementation(project(":packages:adapters"))
    implementation(project(":packages:inference"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Crypto (Apache-2.0) — AES-256-GCM AEAD & Ed25519 signature verification
    implementation(libs.tink.android)

    // Google Play Billing Library (Android SDK License Agreement — explicit policy exception)
    implementation(libs.play.billing.ktx)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.automator)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

// Lock the runtime graph used to produce the distributable app, including transitive modules.
configurations.matching { it.name == "releaseRuntimeClasspath" }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

// These tests read the packaged files directly, outside the test classpath.
tasks.withType<Test>().configureEach {
    val assets = rootProject.layout.projectDirectory.dir("apps/android/app/src/main/assets")
    inputs.files(assets.file("catalog.json"), assets.file("catalog_manifest.json"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
