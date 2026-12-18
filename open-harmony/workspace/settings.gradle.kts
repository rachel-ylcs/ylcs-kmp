import love.yinlin.adaptation.includeHarmonyProjects
import love.yinlin.adaptation.inheritHarmonyAndroidSdk
import love.yinlin.adaptation.useHarmonyWorkspace

pluginManagement {
    includeBuild("../../build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins { id("love.yinlin.adaptation.settings") }

rootProject.name = "harmony-workspace"
val repository = settingsDir.resolve("../..").canonicalFile
useHarmonyWorkspace(repository)
if (gradle.extensions.extraProperties.has("rachel.harmony.modules")) {
    inheritHarmonyAndroidSdk(repository)
    enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
    includeHarmonyProjects(repository, setOf(":ylcs-module:platform:native:harmony:core"))
}
