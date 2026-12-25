plugins {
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
