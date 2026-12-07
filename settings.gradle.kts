pluginManagement {
    includeBuild("build-logic")
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "lumen"

listOf("core", "minestom", "scripts").forEach { module ->
    include(":lumen-$module")
    project(":lumen-$module").projectDir = file(module)
}

include(":examples")
