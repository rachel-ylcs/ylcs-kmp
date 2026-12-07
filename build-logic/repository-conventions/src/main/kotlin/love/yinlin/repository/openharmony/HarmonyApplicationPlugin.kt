package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import love.yinlin.gradle.HarmonyApplication
import love.yinlin.gradle.HarmonyApplicationTasks
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.plugin.mpp.SharedLibrary
import java.io.File

class HarmonyApplicationPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("love.yinlin.harmony-bridge")
        val shared = project.gradle.extensions.extraProperties
        if (shared.get("rachel.harmony.enabled") != true) return
        val sdkVersions = BuildDefaults.Harmony().apply {
            useHarmonySdkProfile(shared.get("rachel.harmony.sdkProfile") as Map<*, *>)
        }
        val directory = shared.get("rachel.harmony.directory") as File
        val signingDirectory = directory.parentFile.harmonySigningDirectory()
        val useLocalSigning = signingDirectory.resolve("harmonyKey.p12").isFile
        val application = project.extensions.create("harmonyApplication", HarmonyApplication::class.java)
        application.sources.convention(project.layout.projectDirectory.dir("hap"))
        project.configureHarmonyHapDefaults(sdkVersions)
        project.tasks.withType(BuildHarmonyHap::class.java).configureEach {
            sources.set(application.sources)
            composeResources.set(application.composeResources)
            composeAbility.fileProvider(project.providers.provider {
                val appModule = ":ylcs-module:compose:app"
                val usesComposeApp = project.configurations.findByName("harmonyMainImplementation")
                    ?.allDependencies?.withType(ProjectDependency::class.java)?.any { it.path == appModule } == true
                if (usesComposeApp) directory.parentFile.resolve("ylcs-module/compose/app/src/harmonyMain/arkts/ComposeAbility.ets")
                else null
            })
            napiModule.set(application.napiModule)
            napiSource.set(application.napiModule.map { "entry/src/main/cpp/$it.c" })
        }
        val devEcoMode = project.providers.gradleProperty("harmony.devEcoBuildMode").map { mode ->
            require(mode == "debug" || mode == "release") { "Unsupported DevEco build mode: $mode" }
            mode
        }.orElse("debug")
        val prepareDevEco = project.tasks.register<BuildHarmonyHap>(HarmonyApplicationTasks.PrepareDevEco) {
            group = "build"
            description = "Prepare native libraries and generated sources for DevEco Studio"
            buildMode.set(devEcoMode)
            prepareDevEco.set(true)
        }

        val variants = mapOf(
            NativeBuildType.DEBUG to Triple(HarmonyApplicationTasks.AssembleDebug, HarmonyApplicationTasks.InstallRunDebug, HarmonyApplicationTasks.SignDebug),
            NativeBuildType.RELEASE to Triple(HarmonyApplicationTasks.AssembleRelease, HarmonyApplicationTasks.InstallRunRelease, HarmonyApplicationTasks.SignRelease),
        )
        val buildTasks = variants.mapValues { (type, names) ->
            val mode = type.name.lowercase()
            val assemble = project.tasks.register<BuildHarmonyHap>(names.first) {
                group = "build"
                description = "Package the $mode OpenHarmony ARM64 shared library as a HAP"
                buildMode.set(mode)
                val path = if (type == NativeBuildType.DEBUG) "hap" else "hap/release"
                outputHap.set(project.layout.buildDirectory.file("$path/${project.name}-unsigned.hap"))
            }
            val sign = project.tasks.register<SignHarmonyHap>(names.third) {
                group = "build"
                description = "Sign the $mode HAP with the configured certificate and provisioning profile"
                inputHap.set(assemble.flatMap { it.outputHap })
                sdkManifest.set(assemble.flatMap { it.sdkManifest })
                localSigningDirectory.fileValue(signingDirectory)
                val path = if (type == NativeBuildType.DEBUG) "hap" else "hap/release"
                signedHap.set(project.layout.buildDirectory.file("$path/${project.name}-signed.hap"))
                outputs.upToDateWhen { false }
            }
            project.tasks.register<RunHarmonyHap>(names.second) {
                group = "application"
                description = "Install and run the $mode HAP on the configured OpenHarmony device"
                val runtime = project.providers.gradleProperty("harmony.runtimeOS").orElse("OpenHarmony")
                doFirst { check(useLocalSigning || runtime.get() == "OpenHarmony") { "The emulator test signature requires an OpenHarmony HAP" } }
                configureRunHarmonyHap(project, assemble, application.sources, mode)
                if (useLocalSigning) personalSignedHap.set(sign.flatMap { it.signedHap })
            }
            assemble
        }

        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            kotlin.targets.withType(KotlinNativeTarget::class.java).matching { it.name == "ohosArm64" }.configureEach {
                binaries.withType(SharedLibrary::class.java).configureEach {
                    val link = linkTaskProvider
                    val library = link.map { it.outputFile.get() }
                    val tasks = listOf(buildTasks.getValue(buildType)) + listOfNotNull(prepareDevEco.takeIf { buildType.name.lowercase() == devEcoMode.get() })
                    for (task in tasks) {
                        task.configure {
                            nativeLibrary.fileProvider(library)
                            nativeHeader.fileProvider(library.map { it.resolveSibling("${it.nameWithoutExtension}_api.h") })
                        }
                    }
                }
            }
        }
    }
}
