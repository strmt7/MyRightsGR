import groovy.json.JsonSlurper
import java.nio.file.Files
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
val gazetteIndex = providers.gradleProperty("myrightsGazette")
val delivery = providers.gradleProperty("myrightsPlayDelivery").orNull
val playPreview = delivery != null
val playData = delivery?.takeUnless { it == "true" }?.let {
    rootProject.file("apps/android/playpacks/build/inputs/$it")
}
require(!playPreview || !gazetteIndex.isPresent) { "Select exactly one delivery path for the Gazette" }
val reporting = providers.gradleProperty("myrightsFirebase").orNull == "true"
require(!playPreview || !reporting) { "Play evaluation runs without reporting" }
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
    if (playPreview) {
        dynamicFeatures += setOf(":apps:android:conversation")
        assetPacks += rootProject.findProject(":apps:android:playpacks")?.childProjects?.values
            ?.map { it.path }.orEmpty()
    }
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        // Bundletool requires identical ABI sets in every native module. LiteRT
        // omits 32-bit x86. Keep ARMv7 guides and both 64-bit architectures.
        if (playPreview) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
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
            buildConfigField("boolean", "PRIVATE_GAZETTE", "false")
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
            buildConfigField("boolean", "PRIVATE_GAZETTE", gazetteIndex.isPresent.toString())
        }
        debug {
            buildConfigField("boolean", "CRASH_REPORTS_CONFIGURED", "false")
            buildConfigField("boolean", "PRIVATE_GAZETTE", gazetteIndex.isPresent.toString())
            applicationIdSuffix = ".debug"
            manifestPlaceholders["launcherTitle"] = "Dev · GR"
            isDebuggable = true
        }
    }

    sourceSets {
        if (playPreview) {
            getByName("test").kotlin.directories.add("src/playTest/java")
            getByName("androidTest").kotlin.directories.add("src/playAndroidTest/java")
        }
        for (type in listOf("debug", "assistant")) {
            getByName(type).apply {
                if (playPreview) {
                    kotlin.directories.add("src/play/java")
                    res.directories.add("src/play/res")
                    assets.directories.add("src/play/assets")
                    playData?.let { assets.directories.add(it.resolve("index").path) }
                } else {
                    assets.directories.add("src/bundledEngine/assets")
                    kotlin.directories.addAll(listOf(
                        "src/device/java", "src/bundledEngine/java", "../conversation/src/main/java"
                    ))
                }
            }
        }
        getByName("release").kotlin.directories.add("src/device/java")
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
    for (variant in listOf("debugImplementation", "assistantImplementation")) {
        if (playPreview) {
            // The standalone ListenableFuture JAR and Android Guava contain
            // the same class. Resolve it once in the base shared by both splits.
            add(variant, libs.guava.android)
            add(variant, libs.play.feature.delivery)
            add(variant, libs.play.asset.delivery)
        } else {
            add(variant, libs.litertlm.android)
        }
    }
    constraints {
        // Play Billing also needs transport and encoding. Keep the reviewed shared versions
        // when the optional reporting BOM is absent, without pulling in its runtime.
        implementation(libs.transport.api)
        implementation(libs.transport.backend)
        implementation(libs.transport.runtime)
        implementation(libs.play.basement)
        implementation(libs.play.tasks)
        implementation(libs.encoding.json)
        implementation(libs.encoding.proto)
        implementation(libs.encoding.core)
        for (variant in listOf("debugImplementation", "assistantImplementation")) {
            add(variant, libs.guava.android)
            add(variant, libs.gson)
            add(variant, libs.errorprone)
            add(variant, libs.jspecify)
            add(variant, libs.kotlin.reflect)
        }
    }
    implementation(project(":packages:domain"))
    implementation(project(":packages:rules"))
    implementation(project(":packages:retrieval"))
    implementation(project(":packages:adapters"))
    implementation(project(":packages:inference"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.core)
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

    // The isolated classifier benchmark references the engine API directly.
    // The test APK must never supply engine code to a Play split installation.
    if (playPreview) androidTestCompileOnly(libs.litertlm.android)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.automator)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

// Record the actual transitive graph of each package, including the code split.
if (playPreview) dependencyLocking.lockFile.set(layout.projectDirectory.file("delivery.lockfile"))
configurations.matching {
    (!playPreview && it.name == "releaseRuntimeClasspath") ||
        (!reporting && it.name == "assistantRuntimeClasspath")
}.configureEach {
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

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val evaluation: RegularFileProperty

    @get:Input abstract val runtime: Property<String>

    @get:OutputDirectory
    abstract val destination: DirectoryProperty

    @TaskAction
    fun collect() {
        val coordinates = graph.get().asFile.readLines()
            .filter { runtime.get() in it.substringAfter('=', "").split(',') }
            .map { it.substringBefore('=') }.toSet()
        val evaluationPins = (JsonSlurper().parse(evaluation.get().asFile) as Map<*, *>)
            .filterKeys { it in coordinates }.entries.associate { (key, value) ->
                key.toString().substringAfter(':').replace(':', '-') to (value as Map<*, *>)["archive_sha256"]
            }.toMutableMap()
        check((runtime.get() == "releaseRuntimeClasspath") == evaluationPins.isEmpty())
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
                val coordinatePin = evaluationPins.remove(archive.nameWithoutExtension)
                val fingerprint by lazy {
                    digest.reset()
                    val buffer = ByteArray(128 * 1024)
                    archive.inputStream().use { input ->
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                        }
                    }
                    HexFormat.of().formatHex(digest.digest())
                }
                if (coordinatePin != null) check(fingerprint == coordinatePin) {
                    "Changed evaluation dependency: ${archive.name}"
                }
                val entry = zip.getEntry("third_party_licenses.txt")
                    ?: zip.getEntry("THIRD_PARTY_NOTICE.txt")
                    ?: zip.getEntry("META-INF/androidx/datastore/datastore-preferences-external-protobuf/LICENSE.txt")
                    ?: (if (coordinatePin != null) zip.getEntry("META-INF/LICENSE") else null)
                    ?: return@use
                if (entry.size == 0L) return@use
                val record = checkNotNull(remaining.remove(fingerprint)) {
                    "Review publisher notices for ${archive.name}"
                }
                val text = zip.getInputStream(entry).use { it.readBytes() }
                val bytes = if (entry.name == "THIRD_PARTY_NOTICE.txt") {
                    zip.getInputStream(checkNotNull(zip.getEntry("LICENSE"))).use { it.readBytes() } +
                        "\n\n".toByteArray() + text
                } else text
                val id = hash(bytes)
                check(id == (record.value as Map<*, *>)["notice_sha256"])
                val name = "$id.txt"
                if (written.add(name)) output.resolve(name).writeBytes(bytes)
                lines += "${record.key}\t$name\n"
            }
        }
        check(remaining.isEmpty() && evaluationPins.isEmpty()) {
            "Missing artifacts from the locked dependency graph"
        }
        output.resolve("index.tsv").writeText(lines.sorted().joinToString(""))
        output.listFiles()?.filter { it.name != "index.tsv" && it.name !in written }?.forEach {
            check(it.isFile && it.delete())
        }
    }
}

// A dynamic feature depends on the base. Its runtime graph therefore
// includes both modules, without adding the engine to the base runtime.
val playNoticeInputs = if (playPreview) {
    val inputs = configurations.dependencyScope("playNoticeScope")
    dependencies.add(inputs.name, dependencies.project(mapOf(
        "path" to ":apps:android:conversation", "configuration" to "evaluationNoticeInputs"
    )))
    configurations.resolvable("playNoticeArchives") { extendsFrom(inputs.get()) }
} else null

fun noticeTask(name: String, preview: Boolean) = tasks.register<CollectEmbeddedNotices>(name) {
    val configuration = if (preview) "assistantRuntimeClasspath" else "releaseRuntimeClasspath"
    val lock = when {
        preview && playPreview -> "../conversation/gradle.lockfile"
        !preview && reporting -> "reporting.lockfile"
        else -> "gradle.lockfile"
    }
    runtime.set(configuration)
    graph.set(layout.projectDirectory.file(lock))
    inventory.set(rootProject.layout.projectDirectory.file("licenses/embedded-notices.json"))
    evaluation.set(rootProject.layout.projectDirectory.file("licenses/evaluation-metadata.json"))
    destination.set(layout.buildDirectory.dir("generated/$name"))
    if (preview && playNoticeInputs != null) {
        archives.from(playNoticeInputs)
    } else {
        archives.from(configurations.named(configuration).map { resolved ->
            resolved.incoming.artifactView { componentFilter { it is ModuleComponentIdentifier } }.files
        })
    }
}

val collectEmbeddedNotices = noticeTask("collectEmbeddedNotices", preview = false)
val collectEvaluationNotices = noticeTask("collectEvaluationNotices", preview = true)

// Optional, private evaluation asset. Never expose a directory of research
// files as an asset source and never attach this task to a release variant.
@org.gradle.work.DisableCachingByDefault(because = "Private publication index")
// The archive can grow independently. Apply the same citation policy to
// either preview, even if a pack was staged before the catalog changed.
abstract class PrepareGazetteIndex : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val index: RegularFileProperty

    @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val verifier: RegularFileProperty

    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalog: ConfigurableFileCollection

    @get:Input abstract val python: Property<String>
    @get:Input abstract val onDemand: Property<Boolean>
    @get:Inject abstract val runner: ExecOperations

    @get:OutputDirectory
    abstract val destination: DirectoryProperty

    @TaskAction
    fun prepare() {
        val file = index.get().asFile
        require(file.length() in 94L..917_570L && !Files.isSymbolicLink(file.toPath()))
        val bytes = file.inputStream().use { it.readNBytes(917_571) }
        runner.exec {
            commandLine(python.get(), verifier.get().asFile.absolutePath, "--verify-stdin")
            standardInput = bytes.inputStream()
        }
        if (onDemand.get()) {
            // Mark successful validation without copying any data into base.
            val report = destination.file("verified.sha256").get().asFile
            report.parentFile.mkdirs()
            report.writeText(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)))
            return
        }
        val directory = destination.get().asFile
        check(!Files.isSymbolicLink(directory.toPath()))
        directory.mkdirs()
        val target = directory.resolve("gazette.mrg")
        check(directory.listFiles()?.all { it == target && it.isFile } == true)
        check(!Files.isSymbolicLink(target.toPath()))
        target.writeBytes(bytes)
    }
}

val playGazette = rootProject.findProject(":apps:android:playpacks:mr_laws_1")?.projectDir
    ?.resolve("src/main/assets/mr_laws_1.bin")
val privateGazette = gazetteIndex.orNull?.let {
    val source = rootProject.file(it).canonicalFile
    require(source.extension == "mrg" && !source.toPath().startsWith(rootProject.projectDir.canonicalFile.toPath())) {
        "Keep the private Gazette index outside the repository"
    }
    source
}
val prepareGazette = (privateGazette ?: playGazette)?.let { source ->
    tasks.register<PrepareGazetteIndex>("prepareGazetteIndex") {
        index.set(source)
        verifier.set(rootProject.file("tools/ingest/gazette_scope.py"))
        catalog.from(rootProject.file("data/sources/sources.json"), rootProject.file("data/procedures/procedures.json"))
        python.set(providers.gradleProperty("myrightsPython").orElse("python"))
        onDemand.set(playPreview)
        destination.set(layout.buildDirectory.dir(if (playPreview) "reports/gazette" else "generated/privateGazette"))
    }
}
if (playGazette != null && prepareGazette != null) {
    tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(prepareGazette) }
}

// These externally staged data and model weights are private evaluation inputs.
// They may only enter test-signed bundles. A production profile needs its own
// approved inventory, rights review and store tests.
if (playPreview) {
    tasks.matching { it.name == "preReleaseBuild" }.configureEach {
        doFirst { error("Private Play inputs are restricted to debug and assistant bundles") }
    }
}

androidComponents.onVariants { variant ->
    if (!playPreview && prepareGazette != null && variant.buildType in setOf("assistant", "debug")) {
        variant.sources.assets?.addGeneratedSourceDirectory(prepareGazette, PrepareGazetteIndex::destination)
    }
    val notices = if (variant.buildType == "release") collectEmbeddedNotices else collectEvaluationNotices
    variant.sources.assets?.addGeneratedSourceDirectory(notices, CollectEmbeddedNotices::destination)
}
