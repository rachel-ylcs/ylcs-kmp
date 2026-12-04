pluginManagement {
    if (gradle.parent == null) includeBuild("../../build-logic")
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "harmony-verification"
apply(from = "../gradle/ports.settings.gradle.kts")

val harmony = gradle.extensions.extraProperties
val appDirectory = settingsDir.resolve("../../ylcs-app/harmony-app").canonicalFile
if (harmony.has("rachel.harmony.modules")) {
    include("application")
    if (gradle.parent == null) {
        apply(from = "../gradle/sdk.settings.gradle.kts")
        include("harmony-app", "harmony-app-feature")
        project(":harmony-app").apply {
            projectDir = appDirectory
            buildFileName = settingsDir.resolve("harmony-app.gradle.kts").relativeTo(projectDir).path
        }
        project(":harmony-app-feature").projectDir = appDirectory.resolve("feature")
    }
}
else if (harmony.get("rachel.harmony.enabled") == false) {
    rootProject.buildFileName = "jvm.gradle.kts"
    include("harmony-app-feature")
    project(":harmony-app-feature").projectDir = appDirectory.resolve("feature")
}
