package love.yinlin.repository.openharmony

import org.gradle.api.Project
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register
import java.io.File

internal abstract class HarmonyWorkspaceAccess : BuildService<BuildServiceParameters.None>

fun Project.registerHarmonyGradle(
    name: String,
    repository: File,
    directory: File,
    vararg tasksToRun: String,
    deviceTarget: String? = null,
    bundleName: String? = null,
    sdkDirectory: File? = null,
    commandLineToolsDirectory: File? = null,
    configure: Exec.() -> Unit,
): TaskProvider<Exec> {
    val parameters = gradle.startParameter
    val workspaceAccess = gradle.sharedServices.registerIfAbsent("harmonyWorkspaceAccess", HarmonyWorkspaceAccess::class.java) {
        maxParallelUsages.set(1)
    }
    val wrapper = repository.resolve(if (harmonyWindows) "gradlew.bat" else "gradlew")
    val forwardedProperties = setOf("rachel.harmony", "rachel.native.compose", "harmony.target", "harmony.runtimeOS", "harmony.devEcoBuildMode", "harmony.sdk.dir", "harmony.sdk.archive",
        "harmony.commandLineTools", "harmony.commandLineTools.archive", "harmony.python", "harmony.jdk17", "harmony.officialNative")
    val args = buildList {
        if (!harmonyWindows) add("bash")
        add(wrapper.absolutePath)
        addAll(listOf("-p", directory.absolutePath, "--no-daemon", "--console=plain",
            "--gradle-user-home", parameters.gradleUserHomeDir.absolutePath, "--max-workers=${parameters.maxWorkerCount}"))
        if (parameters.isOffline) add("--offline")
        if (parameters.isBuildCacheEnabled) add("--build-cache")
        if (!deviceTarget.isNullOrBlank() && "harmony.target" !in parameters.projectProperties) add("-Pharmony.target=$deviceTarget")
        if (bundleName != null) add("-Pharmony.bundleName=$bundleName")
        if (sdkDirectory != null && "harmony.sdk.dir" !in parameters.projectProperties) add("-Pharmony.sdk.dir=${repository.resolve(sdkDirectory).absolutePath}")
        if (commandLineToolsDirectory != null && "harmony.commandLineTools" !in parameters.projectProperties) {
            add("-Pharmony.commandLineTools=${repository.resolve(commandLineToolsDirectory).absolutePath}")
        }
        for ((key, value) in parameters.projectProperties) {
            if (key in forwardedProperties) add("-P$key=$value")
        }
        addAll(tasksToRun)
    }
    return tasks.register<Exec>(name) {
        commandLine(args)
        workingDir(wrapper.parentFile)
        usesService(workspaceAccess)
        configure()
    }
}
