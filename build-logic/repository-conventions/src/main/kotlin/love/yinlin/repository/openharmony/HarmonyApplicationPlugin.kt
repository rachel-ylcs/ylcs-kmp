package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import love.yinlin.gradle.HarmonyApplication
import love.yinlin.gradle.HarmonyApplicationTasks
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.Copy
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
        val application = project.extensions.create("harmonyApplication", HarmonyApplication::class.java)
        application.sources.convention(project.layout.projectDirectory.dir("hap"))
        project.configureHarmonyHapDefaults(sdkVersions)

        val variants = mapOf(
            NativeBuildType.DEBUG to (HarmonyApplicationTasks.AssembleDebug to HarmonyApplicationTasks.RunDebug),
            NativeBuildType.RELEASE to (HarmonyApplicationTasks.AssembleRelease to HarmonyApplicationTasks.RunRelease),
        )
        val buildTasks = variants.mapValues { (type, names) ->
            val mode = type.name.lowercase()
            val assemble = project.tasks.register<BuildHarmonyHap>(names.first) {
                group = "build"
                description = "Package the $mode OpenHarmony ARM64 shared library as a HAP"
                buildMode.set(mode)
                sources.set(application.sources)
                composeResources.set(application.composeResources)
                composeAbility.fileValue(directory.resolve("adaptation/arkui/ComposeAbility.ets"))
                napiModule.set(application.napiModule)
                napiSource.set(application.napiModule.map { "entry/src/main/cpp/$it.c" })
                val path = if (type == NativeBuildType.DEBUG) "hap" else "hap/release"
                outputHap.set(project.layout.buildDirectory.file("$path/${project.name}-unsigned.hap"))
            }
            project.tasks.register<RunHarmonyHap>(names.second) {
                group = "application"
                description = "Install and run the $mode HAP on the configured OpenHarmony device"
                configureRunHarmonyHap(project, assemble, application.sources, mode)
            }
            assemble
        }
        project.tasks.register<Copy>(HarmonyApplicationTasks.Publish) {
            group = "distribution"
            description = "Copy the unsigned OpenHarmony release HAP to the repository outputs"
            from(buildTasks.getValue(NativeBuildType.RELEASE).flatMap { it.outputHap })
            into(directory.parentFile.resolve("outputs"))
        }

        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            kotlin.targets.withType(KotlinNativeTarget::class.java).matching { it.name == "ohosArm64" }.configureEach {
                binaries.withType(SharedLibrary::class.java).configureEach {
                    val link = linkTaskProvider
                    val library = link.map { it.outputFile.get() }
                    buildTasks.getValue(buildType).configure {
                        nativeLibrary.fileProvider(library)
                        nativeHeader.fileProvider(library.map { it.resolveSibling("${it.nameWithoutExtension}_api.h") })
                    }
                }
            }
        }
    }
}
