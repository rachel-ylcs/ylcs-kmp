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

rootProject.name = "rachel-harmony"
val repository = settingsDir.resolve("../..").canonicalFile
gradle.extensions.extraProperties.set("rachel.harmony.prepareOnDemand", true)
useHarmonyWorkspace(repository)
val reports = gradle.extensions.extraProperties
if (reports.has("rachel.harmony.modules")) {
    inheritHarmonyAndroidSdk(repository)
    enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
    reports.set("rachel.harmony.projects", includeHarmonyProjects(repository))
}
