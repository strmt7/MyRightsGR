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
