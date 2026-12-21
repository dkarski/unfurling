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
        // Ink UI from the public repository; -PinkUiRepo=<directory or URL> overrides it.
        maven {
            url = uri(providers.gradleProperty("inkUiRepo").getOrElse("https://dkarski.github.io/ink-shared/"))
            metadataSources { gradleMetadata() }
            content { includeModule("dev.dkarski.ink", "ink-ui") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "unfurling-kompakt"
include(":app")
