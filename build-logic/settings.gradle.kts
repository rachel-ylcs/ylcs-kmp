pluginManagement {
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }

    versionCatalogs {
        create("libs") {
            from(files("../libs.versions.toml"))
        }
    }
}

rootProject.name = "rachel-build-logic"

apply(from = "../gradle/wrapper/check-version.settings.gradle.kts")
apply(from = "gradle/adaptation-publications.settings.gradle.kts")

include(
    "public-plugin",
    "repository-conventions",
    "benchmark-conventions",
    "native-bridge",
    "adaptation-registry",
    "adaptation-plugin",
    "harmony-bridge",
    "kar-release"
)
