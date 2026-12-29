import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    id("com.android.dynamic-feature")
}

android {
    namespace = "gr.myrights.conversation"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig { minSdk = 26 }
    buildTypes {
        create("assistant") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":apps:android:app"))
    implementation(libs.litertlm.android)
    implementation(libs.kotlinx.coroutines.android)
    constraints {
        implementation(libs.guava.android)
        implementation(libs.kotlin.reflect)
    }
}

configurations.matching { it.name == "assistantRuntimeClasspath" }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

// Expose publisher archives, never feature classes, to the base notice task.
// This is separate from the app's compile and runtime classpaths.
configurations.consumable("evaluationNoticeInputs") {
    val runtime = configurations.named("assistantRuntimeClasspath")
    outgoing.artifacts(runtime.flatMap {
        it.incoming.artifactView { componentFilter { component -> component is ModuleComponentIdentifier } }
            .files.elements
    }.map { elements -> elements.map { it.asFile } })
}
