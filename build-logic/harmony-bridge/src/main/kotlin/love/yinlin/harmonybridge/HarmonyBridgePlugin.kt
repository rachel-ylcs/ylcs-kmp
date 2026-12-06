@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.InternalKotlinGradlePluginApi::class)

package love.yinlin.harmonybridge

import love.yinlin.adaptation.localAdaptation
import love.yinlin.adaptation.requireHarmonyMavenVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.Attribute
import org.gradle.api.model.ObjectFactory
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.configureOrCreate
import org.jetbrains.kotlin.gradle.plugin.KLIB_COMMONIZER_CLASSPATH_CONFIGURATION_NAME
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.android.internal.InternalKotlinTargetPreset
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import java.io.File
import javax.inject.Inject

abstract class HarmonyBridgeExtension @Inject constructor(objects: ObjectFactory) {
    internal val mavenRedirects = objects.mapProperty(String::class.java, String::class.java).convention(emptyMap()).apply {
        finalizeValueOnRead()
    }

    fun redirect(upstream: String, publication: String) {
        require(upstream.split(':').let { it.size == 3 && it.none(String::isBlank) }) {
            "OpenHarmony upstream dependency must be group:artifact:version: $upstream"
        }
        require(publication.split(':').let { it.size == 3 && it.none(String::isBlank) }) {
            "OpenHarmony publication must be group:artifact:version: $publication"
        }
        mavenRedirects.put(upstream, publication)
    }
}

class HarmonyBridgePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val bridge = project.extensions.create("harmonyBridge", HarmonyBridgeExtension::class.java)
        val shared = project.gradle.extensions.extraProperties
        if (!shared.has("rachel.harmony.konanData") || shared.get("rachel.harmony.enabled") != true) return
        val workspace = shared.get("rachel.harmony.workspace") as File
        val konanData = shared.get("rachel.harmony.konanData") as File
        @Suppress("UNCHECKED_CAST")
        val ports = shared.properties["rachel.harmony.modules"] as? Map<String, String> ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val mavenPorts = shared.get("rachel.harmony.mavenPorts") as Map<String, Pair<String, String>>
        @Suppress("UNCHECKED_CAST")
        val portPaths = shared.properties["rachel.harmony.portPaths"] as? Map<String, String> ?: emptyMap()
        val useMavenPorts = ports.isEmpty()
        val portVersion = shared.get("rachel.adaptation.harmony.version") as String
        val projectsByCoordinate = ports.entries.associate { (name, coordinate) -> coordinate to name } + mapOf(
            "org.jetbrains.compose.runtime:runtime" to "compose-runtime",
            "org.jetbrains.compose.runtime:runtime-saveable" to "runtime-saveable",
        )
        project.extensions.extraProperties.set("kotlin.native.home", workspace.resolve("dist").absolutePath)

        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            project.configurations.named(KLIB_COMMONIZER_CLASSPATH_CONFIGURATION_NAME).configure {
                // The JVM commonizer reads KonanTarget independently of the patched Native compiler.
                exclude(mapOf("group" to "org.jetbrains.kotlin", "module" to "kotlin-native-utils"))
                val kotlinVersion = shared.get("rachel.harmony.kotlin") as String
                dependencies.add(project.dependencies.create(project.files(workspace.resolve("kotlin-native-utils.jar"))))
                dependencies.add(project.dependencies.create("org.jetbrains.kotlin:kotlin-klib-commonizer-embeddable:$kotlinVersion"))
            }
            @Suppress("UNCHECKED_CAST")
            val preset = kotlin.presetFunctions.presets.getByName("ohosArm64") as InternalKotlinTargetPreset<KotlinNativeTarget>
            val target = kotlin.presetFunctions.configureOrCreate("ohosArm64", preset, project)
            for ((compilation, suffix) in mapOf("main" to "Main", "test" to "Test")) {
                val harmonySources = kotlin.sourceSets.maybeCreate("harmony$suffix")
                harmonySources.dependsOn(kotlin.sourceSets.getByName("common$suffix"))
                target.compilations.getByName(compilation).defaultSourceSet.dependsOn(harmonySources)
            }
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
                        val upstream = requested as? ModuleComponentSelector ?: return@all
                        val coordinate = "${upstream.group}:${upstream.module}"
                        val adapted = project.gradle.localAdaptation(coordinate, setOf("ohos_arm64"))
                        if (adapted != null) {
                            check(upstream.version.isEmpty() || upstream.version == adapted.version) {
                                "OpenHarmony adaptation of $coordinate is pinned to ${adapted.version}, requested ${upstream.version}"
                            }
                            useTarget(adapted.selector { project(it) }, "Local OpenHarmony adaptation of $coordinate")
                            return@all
                        }
                        val publication = bridge.mavenRedirects.get()["$coordinate:${upstream.version}"] ?: if (useMavenPorts) {
                            mavenPorts[coordinate]?.let { (version, canonical) ->
                                upstream.requireHarmonyMavenVersion(version)
                                "love.yinlin.adaptation.harmony.$canonical:$portVersion"
                            }
                        }
                        else null
                        if (publication != null) useTarget(module(publication), "OpenHarmony ARM64 Maven port")
                        else {
                            if (shared.properties["rachel.harmony.rootConsumer"] == true) return@all
                            val local = projectsByCoordinate[coordinate] ?: return@all
                            useTarget(project(portPaths.getValue(local)), "OpenHarmony ARM64 port")
                        }
                    }
                }
            }
        }
    }
}
