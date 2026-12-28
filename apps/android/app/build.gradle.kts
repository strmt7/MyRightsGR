import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// A clean checkout is an offline preview. Never infer permission to connect
// or upload mappings from the mere presence of a developer configuration.
val reporting = providers.gradleProperty("myrightsFirebase").orNull == "true"
val publishMapping = providers.gradleProperty("myrightsUploadMapping").orNull == "true"
require(!publishMapping || reporting) { "Mapping upload requires a configured Firebase build" }
if (reporting) {
    dependencyLocking.lockFile.set(layout.projectDirectory.file("reporting.lockfile"))
    require(file("src/release/google-services.json").isFile) { "Missing private release configuration" }
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
    // This application has no registered Firebase debug client.
    tasks.matching { it.name in setOf("processDebugGoogleServices", "processAssistantGoogleServices") }.configureEach { enabled = false }
}

android {
    namespace = "gr.myrights.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "gr.myrights.app"
        manifestPlaceholders["launcherTitle"] = "@string/app_name"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.0.0-alpha.4"
    }

    // All supported languages must be switchable offline after a Play install.
    bundle { language { enableSplit = false } }

    androidResources {
        localeFilters += listOf("el", "en", "sq", "ro", "bg", "sr", "tr")
    }

    sourceSets {
        getByName("debug").manifest.srcFile("src/offline/AndroidManifest.xml")
        getByName("release").manifest.srcFile(
            if (reporting) "src/reporting/AndroidManifest.xml" else "src/offline/AndroidManifest.xml"
        )
    }

    buildTypes {
        release {
            buildConfigField("boolean", "CRASH_REPORTS_CONFIGURED", reporting.toString())
            if (reporting) {
                configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                    mappingFileUploadEnabled = publishMapping
                }
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Release signing MUST be configured via environment / local offline keystore,
            // never committed to Git.
        }
        create("assistant") {
            // Installable, offline evaluation. Upgrade the existing local alpha with the same test key.
            initWith(getByName("release"))
            matchingFallbacks += "release"
            proguardFile("assistant-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "CRASH_REPORTS_CONFIGURED", "false")
        }
        debug {
            buildConfigField("boolean", "CRASH_REPORTS_CONFIGURED", "false")
            applicationIdSuffix = ".debug"
            manifestPlaceholders["launcherTitle"] = "Dev · GR"
            isDebuggable = true
        }
    }

    sourceSets {
        getByName("debug").kotlin.directories.addAll(listOf("src/localAi/java", "src/offline/java"))
        getByName("release").apply {
            kotlin.directories.add(if (reporting) "src/reporting/java" else "src/offline/java")
            if (reporting) assets.directories.add("src/reporting/assets")
        }
        getByName("assistant").apply {
            kotlin.directories.addAll(listOf("src/localAi/java", "src/offline/java"))
            manifest.srcFile("src/offline/AndroidManifest.xml")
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
    // The local evaluation APK shares its engine with instrumented tests.
    debugImplementation(libs.litertlm.android)
    add("assistantImplementation", libs.litertlm.android)
    constraints {
        // Play Billing also needs transport and encoding. Keep the reviewed shared versions
        // when the optional reporting BOM is absent, without pulling in its runtime.
        implementation("com.google.android.datatransport:transport-api:5.0.0")
        implementation("com.google.android.datatransport:transport-backend-cct:5.0.0")
        implementation("com.google.android.datatransport:transport-runtime:5.0.0")
        implementation("com.google.android.gms:play-services-basement:18.10.0")
        implementation("com.google.android.gms:play-services-tasks:18.4.1")
        implementation("com.google.firebase:firebase-encoders-json:19.0.0")
        implementation("com.google.firebase:firebase-encoders-proto:17.0.0")
        implementation("com.google.firebase:firebase-encoders:18.0.0")
        for (variant in listOf("debugImplementation", "assistantImplementation")) {
            add(variant, "com.google.guava:guava:33.8.0-android") {
                because("Use Android Guava for the optional LiteRT runtime")
            }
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
    implementation(libs.play.billing)
    if (reporting) {
        releaseImplementation(platform(libs.firebase.bom))
        releaseImplementation(libs.firebase.crashlytics)
    }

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

// Extract publisher text from the same locked AARs as the release app. Never
// check third-party attribution text or machine-specific cache paths into Git.
@CacheableTask
abstract class CollectEmbeddedNotices : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE)
    abstract val archives: ConfigurableFileCollection

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val inventory: RegularFileProperty

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val graph: RegularFileProperty

    @get:OutputDirectory
    abstract val destination: DirectoryProperty

    @TaskAction
    fun collect() {
        val coordinates = graph.get().asFile.readLines().filter { it.endsWith("=releaseRuntimeClasspath") }
            .map { it.substringBefore('=') }.toSet()
        val expected = (JsonSlurper().parse(inventory.get().asFile) as Map<*, *>)
            .filterKeys { it in coordinates }
        val remaining = expected.entries.associateBy {
            (it.value as Map<*, *>)["archive_sha256"] as String
        }.toMutableMap()
        check(remaining.isNotEmpty() && remaining.size == expected.size)
        val output = destination.dir("notices").get().asFile
        output.mkdirs()
        val lines = mutableListOf<String>()
        val written = mutableSetOf<String>()
        val digest = MessageDigest.getInstance("SHA-256")
        fun hash(bytes: ByteArray) = HexFormat.of().formatHex(digest.digest(bytes))
        for (archive in archives.files) {
            ZipFile(archive).use { zip ->
                val entry = zip.getEntry("third_party_licenses.txt")
                    ?: zip.getEntry("META-INF/androidx/datastore/datastore-preferences-external-protobuf/LICENSE.txt")
                    ?: return@use
                if (entry.size == 0L) return@use
                val record = checkNotNull(remaining.remove(hash(archive.readBytes()))) {
                    "Review publisher notices for ${archive.name}"
                }
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                val id = hash(bytes)
                check(id == (record.value as Map<*, *>)["notice_sha256"])
                val name = "$id.txt"
                if (written.add(name)) output.resolve(name).writeBytes(bytes)
                lines += "${record.key}\t$name\n"
            }
        }
        check(remaining.isEmpty()) { "Missing reviewed release archives" }
        output.resolve("index.tsv").writeText(lines.sorted().joinToString(""))
        output.listFiles()?.filter { it.name != "index.tsv" && it.name !in written }?.forEach {
            check(it.isFile && it.delete())
        }
    }
}

val collectEmbeddedNotices = tasks.register<CollectEmbeddedNotices>("collectEmbeddedNotices") {
    graph.set(layout.projectDirectory.file(if (reporting) "reporting.lockfile" else "gradle.lockfile"))
    inventory.set(rootProject.layout.projectDirectory.file("licenses/embedded-notices.json"))
    destination.set(layout.buildDirectory.dir("generated/thirdPartyAssets"))
    archives.from(configurations.named("releaseRuntimeClasspath").map { runtime ->
        runtime.incoming.artifactView { componentFilter { it is ModuleComponentIdentifier } }.files
    })
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(collectEmbeddedNotices, CollectEmbeddedNotices::destination)
}
