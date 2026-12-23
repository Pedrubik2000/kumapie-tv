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
rootProject.name = "kumapie-tv"
include(":core", ":app", ":mobile", ":lang", ":desktop", ":kumahub", ":hachidori-android")
project(":hachidori-android").projectDir = file("hachidori/android/lib")
include(":hachidori-pc")
include(":settings-persistence")
project(":hachidori-pc").projectDir = file("hachidori/android/pc")
