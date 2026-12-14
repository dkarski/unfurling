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
        providers.gradleProperty("inkUiRepo").orNull?.let { repo ->
            maven {
                url = uri(repo)
                metadataSources { gradleMetadata() }
                content { includeModule("dev.dkarski.ink", "ink-ui") }
            }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "unfurling-kompakt"
include(":app")
