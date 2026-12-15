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
rootProject.name = "nova"
include(":core", ":ui", ":app")

/* The old WebView tree also owns a folder called app/. The new application lives in nova-app/,
   so the two never share a module. */
project(":app").projectDir = file("nova-app")
