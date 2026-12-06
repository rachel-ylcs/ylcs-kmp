pluginManagement {
    includeBuild("../build-logic")
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}

plugins {
    id("ylcs.open-harmony.settings")
}

rootProject.name = "rachel-open-harmony"
apply(from = "gradle/toolchain.settings.gradle.kts")

buildCache {
    local { directory = file("../vendor/open-harmony/gradle-build-cache") }
}
