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
