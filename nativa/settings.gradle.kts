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
rootProject.name = "cunicars-nativa"
include(":core")
// El módulo :app necesita el SDK de Android; sin él (por ejemplo para correr solo los tests del núcleo)
// se puede saltear con -PsoloCore=true
if (providers.gradleProperty("soloCore").orNull != "true") include(":app")
