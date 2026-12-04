package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.SharedLibrary
import java.io.File

abstract class HarmonyApplication {
    abstract val sources: DirectoryProperty
    abstract val napiModule: Property<String>
    abstract val composeResources: DirectoryProperty
}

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

        val assemble = project.tasks.register<BuildHarmonyHap>("assembleHarmonyHap") {
            group = "build"
            description = "Package this module's OpenHarmony ARM64 shared library as a HAP"
            sources.set(application.sources)
            composeResources.set(application.composeResources)
            composeAbility.fileValue(directory.resolve("adaptation/arkui/ComposeAbility.ets"))
            napiModule.set(application.napiModule)
            napiSource.set(application.napiModule.map { "entry/src/main/cpp/$it.c" })
            outputHap.set(project.layout.buildDirectory.file("hap/${project.name}-unsigned.hap"))
        }

        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            kotlin.targets.withType(KotlinNativeTarget::class.java).matching { it.name == "ohosArm64" }.configureEach {
                binaries.withType(SharedLibrary::class.java).matching { it.name == "debugShared" }.configureEach {
                    val link = linkTaskProvider
                    val library = link.map { it.outputFile.get() }
                    assemble.configure {
                        nativeLibrary.fileProvider(library)
                        nativeHeader.fileProvider(library.map { it.resolveSibling("${it.nameWithoutExtension}_api.h") })
                    }
                }
            }
        }
    }
}
