import love.yinlin.adaptation.includeHarmonyProjects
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
val reports = gradle.extensions.extraProperties
// Only the business build needs type-safe project accessors; the IDE port build retains directory names.
reports.set("rachel.harmony.businessBuild", true)
useHarmonyWorkspace(repository)
if (reports.has("rachel.harmony.modules")) {
    enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
    reports.set("rachel.harmony.projects", includeHarmonyProjects(repository))
}
