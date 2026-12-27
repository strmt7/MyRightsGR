plugins {
    id("com.android.lint")
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":packages:domain"))
    api(project(":packages:rules"))
    testImplementation(libs.junit)
}

// These tests read the packaged files directly, outside the test classpath.
tasks.withType<Test>().configureEach {
    val assets = rootProject.layout.projectDirectory.dir("apps/android/app/src/main/assets")
    inputs.files(assets.file("catalog.json"), assets.file("catalog_manifest.json"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
