@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.InternalKotlinGradlePluginApi::class)

package love.yinlin.repository.openharmony

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.Attribute
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.configureOrCreate
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.android.internal.InternalKotlinTargetPreset
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import java.io.File

class HarmonyBridgePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val shared = project.gradle.extensions.extraProperties
        check(shared.has("rachel.harmony.enabled")) { "Load the OpenHarmony port settings before applying the bridge." }
        if (shared.get("rachel.harmony.enabled") != true) return
        val workspace = shared.get("rachel.harmony.workspace") as File
        val konanData = shared.get("rachel.harmony.konanData") as File
        @Suppress("UNCHECKED_CAST")
        val ports = shared.get("rachel.harmony.modules") as Map<String, String>
        val projectsByCoordinate = ports.entries.associate { (name, coordinate) -> coordinate to name } + mapOf(
            "org.jetbrains.compose.runtime:runtime" to "compose-runtime",
            "org.jetbrains.compose.runtime:runtime-saveable" to "runtime-saveable",
        )
        project.extensions.extraProperties.set("kotlin.native.home", workspace.resolve("dist").absolutePath)

        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            @Suppress("UNCHECKED_CAST")
            val preset = kotlin.presetFunctions.presets.getByName("ohosArm64") as InternalKotlinTargetPreset<KotlinNativeTarget>
            val target = kotlin.presetFunctions.configureOrCreate("ohosArm64", preset, project)
            val harmonyMain = kotlin.sourceSets.maybeCreate("harmonyMain")
            harmonyMain.dependsOn(kotlin.sourceSets.getByName("commonMain"))
            target.compilations.getByName("main").defaultSourceSet.dependsOn(harmonyMain)
            val dataDir = konanData.invariantSeparatorsPath
            target.compilations.configureEach {
                cinterops.configureEach { extraOpts("-Xkonan-data-dir", dataDir) }
            }
            project.tasks.withType(KotlinNativeCompile::class.java).configureEach {
                if (name.endsWith("OhosArm64")) compilerOptions.freeCompilerArgs.add("-Xkonan-data-dir=$dataDir")
            }
            project.tasks.withType(KotlinNativeLink::class.java).configureEach {
                if (name.endsWith("OhosArm64")) toolOptions.freeCompilerArgs.add("-Xkonan-data-dir=$dataDir")
            }
            val nativeTarget = Attribute.of("org.jetbrains.kotlin.native.target", String::class.java)
            project.configurations.configureEach {
                val configurationAttributes = attributes
                resolutionStrategy.dependencySubstitution {
                    all {
                        if (configurationAttributes.getAttribute(nativeTarget) != "ohos_arm64") return@all
                        val module = requested as? ModuleComponentSelector ?: return@all
                        val local = projectsByCoordinate["${module.group}:${module.module}"] ?: return@all
                        useTarget(project(":$local"), "OpenHarmony ARM64 port")
                    }
                }
            }
        }
    }
}
