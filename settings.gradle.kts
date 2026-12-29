import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.HexFormat

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "MyRightsGR"

include(":packages:domain")
include(":packages:rules")
include(":packages:retrieval")
include(":packages:adapters")
include(":packages:inference")
include(":apps:android:app")

// AGP, its lint worker and the debug runtime resolve independently. Correct
// known requests only, so a newer upstream version can still win conflicts.
// Keep these build tools off the shipped runtime classpath.
val toolUpdates = mapOf(
    "org.bouncycastle:bcprov-jdk18on" to ("1.80.2" to "1.87"),
    "org.bouncycastle:bcpkix-jdk18on" to ("1.80.2" to "1.87"),
    "org.bouncycastle:bcutil-jdk18on" to ("1.80.2" to "1.87"),
    "com.google.guava:guava" to ("33.4.0-jre" to "33.8.0-jre"),
    "org.bitbucket.b_c:jose4j" to ("0.9.5" to "0.9.7"),
    "org.jdom:jdom2" to ("2.0.6" to "2.0.6.1"),
    "org.apache.commons:commons-lang3" to ("3.16.0" to "3.22.0"),
    "org.apache.httpcomponents:httpclient" to ("4.5.6" to "4.5.14"),
    "org.apache.httpcomponents:httpmime" to ("4.5.6" to "4.5.14")
)
fun org.gradle.api.artifacts.Configuration.updateBuildTools() {
    val updates = toolUpdates
    resolutionStrategy.eachDependency {
        val update = updates["${requested.group}:${requested.name}"]
        if (update != null && requested.version == update.first) {
            useVersion(update.second)
            because("Apply patched Android tool dependencies until the parent upgrades")
        }
    }
}

gradle.beforeProject {
    buildscript.configurations.named("classpath") { updateBuildTools() }
    configurations.matching { it.name == "androidLintTool" }.configureEach { updateBuildTools() }
}

// Play preview modules have no role in a clean, offline checkout. The property is
// either "true" (engine only) or a content address from tools/play/stage_delivery.py.
providers.gradleProperty("myrightsPlayDelivery").orNull?.let { digest ->
    require(digest == "true" || digest.matches(Regex("[a-f0-9]{64}"))) { "Invalid Play delivery selection" }
    include(":apps:android:conversation")
    if (digest != "true") {
        val root = file("apps/android/playpacks/build/inputs/$digest")
        val manifest = root.resolve("index/delivery.json")
        fun checked(path: File) = path.canonicalFile == path.absoluteFile
        require(checked(root) && checked(manifest) && manifest.length() in 1..8192)
        require(manifest.parentFile.listFiles()?.toList() == listOf(manifest))
        val data = manifest.readBytes()
        require(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)) == digest)
        val index = JsonSlurper().parse(data) as Map<*, *>
        require(index["version"] == 1)
        val names = mutableSetOf<String>()
        val counts = mapOf("laws" to 1, "e2b" to 2, "e4b" to 3)
        for (row in index["content"] as List<*>) {
            row as Map<*, *>
            val id = row["id"] as String
            val parts = row["parts"] as List<*>
            require(counts[id] == parts.size)
            for ((i, part) in parts.withIndex()) {
                part as Map<*, *>
                val name = "mr_${id}_${i + 1}"
                require(part["pack"] == name && names.add(name))
                val projectRoot = root.resolve(name)
                val file = projectRoot.resolve("src/main/assets/$name.bin")
                require(checked(file) && file.isFile && file.parentFile.listFiles()?.toList() == listOf(file))
                require(file.length() in 1..1_250_000_000L && file.length() == (part["bytes"] as Number).toLong())
                val path = ":apps:android:playpacks:$name"
                include(path)
                project(path).apply {
                    projectDir = projectRoot
                    // Never execute a build script from the staged data.
                    buildFileName = "../../../../pack.gradle.kts"
                }
            }
        }
        require(names.isNotEmpty())
    }
}
