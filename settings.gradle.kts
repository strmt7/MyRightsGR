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
