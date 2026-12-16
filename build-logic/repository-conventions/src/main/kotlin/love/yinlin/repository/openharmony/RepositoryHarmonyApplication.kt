package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import love.yinlin.gradle.HarmonyApplicationTasks
import love.yinlin.gradle.HarmonyDistribution
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register
import java.io.File

internal fun Project.configureRepositoryHarmonyTasks(repository: File, enabled: Boolean, application: Boolean, harmony: BuildDefaults.Harmony) {
    if (path == ":") {
        tasks.register<InstallHarmonyCommandLineTools>("installHarmonyCommandLineTools") {
            group = "build"
            description = "Install the HarmonyOS packaging tools without DevEco Studio"
            destination.fileValue(repository.resolve("vendor/open-harmony/command-line-tools/$harmonyHost"))
            url.set(harmonyToolsSource(repository, "url"))
            digest.set(harmonyToolsSource(repository, "sha256"))
            archive.fileProvider(providers.gradleProperty("harmony.commandLineTools.archive").map(repository::resolve))
            packagingSdk.fileProvider(providers.environmentVariable("DEVECO_SDK_HOME").map(repository::resolve))
            offline.set(gradle.startParameter.isOffline)
            api.set(harmony.compileSdk)
        }
        registerHarmonyGradle("prepareHarmonySources", repository, repository.resolve("open-harmony"), "syncUpstream",
            sdkDirectory = harmony.sdkDirectory, commandLineToolsDirectory = harmony.commandLineToolsDirectory,
        ) {
            group = "build"
            description = "Prepare OpenHarmony upstream sources and the ARM64 Kotlin/Native toolchain"
        }
        registerHarmonyGradle("prepareHarmonyApp", repository, repository.resolve("open-harmony"), "syncUpstream", "buildSkiko",
            sdkDirectory = harmony.sdkDirectory, commandLineToolsDirectory = harmony.commandLineToolsDirectory,
        ) {
            group = "build"
            description = "Prepare OpenHarmony application dependencies and the Skiko archive"
            mustRunAfter(":prepareHarmonySources")
            mustRunAfter(":installHarmonyCommandLineTools")
        }
        return
    }
    if (!enabled) return
    val prepare = if (application) ":prepareHarmonyApp" else ":prepareHarmonySources"
    val workspace = repository.resolve("gradle/harmony")
    val operations = linkedMapOf("compileKotlinOhosArm64" to "Compile the main Kotlin sources for OpenHarmony ARM64")
    if (application) operations.putAll(mapOf(
        HarmonyApplicationTasks.PrepareDevEco to "Prepare the source DevEco Studio project for local builds",
        HarmonyApplicationTasks.LinkDebug to "Compile and link the OpenHarmony debug shared library",
        HarmonyApplicationTasks.LinkRelease to "Compile and link the OpenHarmony release shared library",
        HarmonyApplicationTasks.AssembleDebug to "Assemble an unsigned HarmonyOS debug HAP",
        HarmonyApplicationTasks.AssembleRelease to "Assemble an unsigned HarmonyOS release HAP",
        HarmonyApplicationTasks.InstallRunDebug to "Install and run the HarmonyOS debug HAP",
        HarmonyApplicationTasks.InstallRunRelease to "Install and run the HarmonyOS release HAP",
        HarmonyApplicationTasks.SignDebug to "Assemble and sign a HarmonyOS debug HAP",
        HarmonyApplicationTasks.SignRelease to "Assemble and sign a HarmonyOS release HAP",
        HarmonyApplicationTasks.SignReleaseApp to "Assemble and sign a HarmonyOS release App Pack (.app)",
    ))
    for ((name, details) in operations) {
        val deploy = name == HarmonyApplicationTasks.InstallRunDebug || name == HarmonyApplicationTasks.InstallRunRelease
        registerHarmonyGradle(name, repository, workspace, "$path:$name",
            deviceTarget = harmony.deviceTarget.takeIf { deploy }, bundleName = harmony.namespace.takeIf { application },
            sdkDirectory = harmony.sdkDirectory, commandLineToolsDirectory = harmony.commandLineToolsDirectory,
        ) {
            group = if (deploy) "application" else "build"
            description = details
            dependsOn(prepare)
            val packaging = application && name !in setOf(HarmonyApplicationTasks.LinkDebug, HarmonyApplicationTasks.LinkRelease, "compileKotlinOhosArm64")
            if (harmonyMac && packaging && harmony.commandLineToolsDirectory == null &&
                !providers.gradleProperty("harmony.commandLineTools").isPresent &&
                harmonyToolsSource(repository, "sha256").isPresent) dependsOn(":installHarmonyCommandLineTools")
        }
    }
}

internal fun Project.configureRepositoryHarmonyDistribution(repository: File, fileName: String) {
    val signed = providers.gradleProperty("harmony.signRelease").map(String::toBoolean).getOrElse(
        providers.environmentVariable("HARMONY_RELEASE_KEYSTORE").orNull?.isNotBlank() == true ||
            repository.harmonySigningDirectory().resolve("harmonyKey.p12").isFile,
    )
    val suffix = if (signed) "signed" else "unsigned"
    val relative = path.removePrefix(":").replace(':', '/')
    val artifact = repository.resolve("gradle/harmony/build/$relative/hap/release/$name-$suffix.hap")
    extensions.add("harmonyDistribution", HarmonyDistribution(
        if (signed) HarmonyApplicationTasks.SignRelease else HarmonyApplicationTasks.AssembleRelease,
        layout.file(providers.provider { artifact }),
        layout.projectDirectory.dir(repository.resolve("outputs").path),
        fileName,
    ))
}
