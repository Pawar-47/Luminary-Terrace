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

rootProject.name = "LuminaryTerrace"
include(":app")
include(":core-engine")
include(":render-25d")
include(":audio-dsp")
include(":levels")
include(":ui-diegetic")
