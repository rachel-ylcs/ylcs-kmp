package love.yinlin.repository.openharmony

import love.yinlin.adaptation.declaresHarmonyTarget
import love.yinlin.gradle.HarmonyApplicationTasks
import love.yinlin.gradle.HarmonyDistribution
import org.gradle.api.Project
import java.io.File

internal fun harmonyApplicationSource(repository: File, path: String): File? {
    val directory = repository.resolve(path.removePrefix(":").replace(':', '/'))
    val script = directory.resolve("build.gradle.kts")
    if (!directory.resolve("hap/entry").isDirectory || !script.isFile || !declaresHarmonyTarget(script.readText())) return null
    return directory
}

internal fun Project.configureRepositoryHarmonyTasks(repository: File, enabled: Boolean) {
    if (path == ":") {
        registerHarmonyGradle("prepareHarmonySources", repository, repository.resolve("open-harmony"), "syncUpstream") {
            group = "build"
            description = "Prepare OpenHarmony upstream sources and the ARM64 Kotlin/Native toolchain"
        }
        registerHarmonyGradle("prepareHarmonyApp", repository, repository.resolve("open-harmony"), "syncUpstream", "buildSkiko") {
            group = "build"
            description = "Prepare OpenHarmony application dependencies and the Skiko archive"
            mustRunAfter(":prepareHarmonySources")
        }
        return
    }
    if (!enabled) return
    val application = harmonyApplicationSource(repository, path) != null
    val prepare = if (application) ":prepareHarmonyApp" else ":prepareHarmonySources"
    val workspace = repository.resolve("gradle/harmony")
    val operations = linkedMapOf("compileKotlinOhosArm64" to "Compile the main Kotlin sources for OpenHarmony ARM64")
    if (application) operations.putAll(mapOf(
        HarmonyApplicationTasks.PrepareDevEco to "Prepare the source DevEco Studio project for local builds",
        HarmonyApplicationTasks.LinkDebug to "Compile and link the OpenHarmony debug shared library",
        HarmonyApplicationTasks.LinkRelease to "Compile and link the OpenHarmony release shared library",
        HarmonyApplicationTasks.AssembleDebug to "Assemble an unsigned OpenHarmony debug HAP",
        HarmonyApplicationTasks.AssembleRelease to "Assemble an unsigned OpenHarmony release HAP",
        HarmonyApplicationTasks.InstallRunDebug to "Install and run the OpenHarmony debug HAP",
        HarmonyApplicationTasks.InstallRunRelease to "Install and run the OpenHarmony release HAP",
        HarmonyApplicationTasks.SignDebug to "Assemble and sign an OpenHarmony debug HAP",
        HarmonyApplicationTasks.SignRelease to "Assemble and sign an OpenHarmony release HAP",
    ))
    for ((name, details) in operations) {
        registerHarmonyGradle(name, repository, workspace, "$path:$name") {
            group = "build"
            description = details
            dependsOn(prepare)
        }
    }
}

internal fun Project.configureRepositoryHarmonyDistribution(repository: File) {
    val signed = providers.gradleProperty("harmony.signRelease").map(String::toBoolean).getOrElse(
        repository.harmonySigningDirectory().resolve("harmonyKey.p12").isFile,
    )
    val suffix = if (signed) "signed" else "unsigned"
    val relative = path.removePrefix(":").replace(':', '/')
    val artifact = repository.resolve("gradle/harmony/build/$relative/hap/release/$name-$suffix.hap")
    extensions.add("harmonyDistribution", HarmonyDistribution(
        if (signed) HarmonyApplicationTasks.SignRelease else HarmonyApplicationTasks.AssembleRelease,
        layout.file(providers.provider { artifact }),
        layout.projectDirectory.dir(repository.resolve("outputs").path),
    ))
}
