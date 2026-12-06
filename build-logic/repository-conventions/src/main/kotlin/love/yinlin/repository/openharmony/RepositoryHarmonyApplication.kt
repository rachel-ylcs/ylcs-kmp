package love.yinlin.repository.openharmony

import love.yinlin.adaptation.declaresHarmonyTarget
import love.yinlin.gradle.HarmonyApplicationTasks
import org.gradle.api.Project
import java.io.File

internal fun harmonyApplicationSource(repository: File, path: String): File? {
    val directory = repository.resolve(path.removePrefix(":").replace(':', '/'))
    val script = directory.resolve("build.gradle.kts")
    if (!directory.resolve("hap/entry").isDirectory || !script.isFile || !declaresHarmonyTarget(script.readText())) return null
    return directory
}

internal fun Project.configureRepositoryHarmonyApplication(repository: File) {
    if (path == ":ylcs-module:build-tool") {
        val prepare = registerHarmonyGradle("prepareHarmonyTests", repository, repository.resolve("open-harmony"), "prepareComposeRuntime") {
            group = "verification"
        }
        for (task in listOf("harmonyTestCompile", "harmonyTest")) {
            registerHarmonyGradle(task, repository, repository.resolve("gradle/harmony"), task) {
                group = "verification"
                dependsOn(prepare)
            }
        }
        return
    }
    if (harmonyApplicationSource(repository, path) == null) return
    val prepare = registerHarmonyGradle("prepareHarmonyApp", repository, repository.resolve("open-harmony"), "prepareComposeRuntime") {
        group = "build"
        description = "Prepare the Kotlin/Native compiler and OpenHarmony dependencies"
    }
    val workspace = repository.resolve("gradle/harmony")
    registerHarmonyGradle("harmonyBuild", repository, workspace, "$path:compileKotlinOhosArm64", "$path:linkDebugSharedOhosArm64") {
        group = "build"
        description = "Compile and link the OpenHarmony debug shared library without packaging a HAP"
        dependsOn(prepare)
    }
    val operations = mapOf(
        HarmonyApplicationTasks.AssembleDebug to "Assemble the OpenHarmony debug HAP",
        HarmonyApplicationTasks.AssembleRelease to "Assemble the OpenHarmony release HAP",
        HarmonyApplicationTasks.RunDebug to "Install and run the OpenHarmony debug HAP",
        HarmonyApplicationTasks.RunRelease to "Install and run the OpenHarmony release HAP",
        HarmonyApplicationTasks.Publish to "Publish the OpenHarmony release HAP to the local outputs",
    )
    for ((name, details) in operations) {
        registerHarmonyGradle(name, repository, workspace, "$path:$name") {
            group = "application"
            description = details
            dependsOn(prepare)
        }
    }
}
