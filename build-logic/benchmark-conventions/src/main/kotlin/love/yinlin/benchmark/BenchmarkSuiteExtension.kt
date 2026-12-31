package love.yinlin.benchmark

import kotlinx.benchmark.gradle.BenchmarkConfiguration
import kotlinx.benchmark.gradle.BenchmarksExtension
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

open class BenchmarkSuiteExtension internal constructor(private val project: Project) {
    internal val groups: MutableList<BenchmarkModuleGroup> = []

    var jvm: Boolean = true
    var web: Boolean = true
    var native: Boolean = true

    fun module(vararg dependencies: Any, jvm: Boolean = true, web: Boolean = true, native: Boolean = true) {
        groups += BenchmarkModuleGroup(dependencies.toList(), jvm, web, native)
    }

    fun compose(vararg dependencies: Any) {
        val kotlin = project.extensions.getByType<KotlinMultiplatformExtension>()
        val nativeCompose = project.gradle.extensions.extraProperties.properties["rachel.native.compose"] == true
        if (!nativeCompose) {
            // Native still compiles the common benchmarks without a Compose Runtime dependency.
            project.pluginManager.withPlugin("org.jetbrains.kotlin.plugin.compose") {
                val compiler = project.extensions.getByType<ComposeCompilerGradlePluginExtension>()
                compiler.targetKotlinPlatforms.set(KotlinPlatformType.entries.filterNot { it == KotlinPlatformType.native }.toSet())
            }
        }
        else if (kotlin.targets.any { it.platformType == KotlinPlatformType.native }) {
            // The benchmark project's own Native configurations resolve transitive Compose dependencies.
            project.pluginManager.apply("love.yinlin.native-bridge")
        }
        val composeMain = kotlin.sourceSets.maybeCreate("composeMain")
        composeMain.dependsOn(kotlin.sourceSets.getByName("commonMain"))
        for (target in kotlin.targets) {
            if (target.platformType == KotlinPlatformType.common) continue
            if (target.platformType == KotlinPlatformType.native && !nativeCompose) continue
            target.compilations.getByName("main").defaultSourceSet.dependsOn(composeMain)
        }
        for (dependency in dependencies) {
            project.dependencies.add(composeMain.implementationConfigurationName, dependency)
        }
    }

    fun profile(block: BenchmarkConfiguration.() -> Unit) = configure("main", block)

    fun smoke(block: BenchmarkConfiguration.() -> Unit) = configure("smoke", block)

    fun desktopResources(directory: Directory) {
        val kotlin = project.extensions.getByType<KotlinMultiplatformExtension>()
        kotlin.sourceSets.getByName("desktopMain").resources.srcDir(directory)
    }

    private fun configure(name: String, block: BenchmarkConfiguration.() -> Unit) {
        val configurations = project.extensions.getByType<BenchmarksExtension>().configurations
        configurations.maybeCreate(name).block()
    }

    internal fun enabledOn(platform: BenchmarkPlatform): Boolean = when (platform) {
        BenchmarkPlatform.Jvm -> jvm
        BenchmarkPlatform.Web -> web
        BenchmarkPlatform.Native -> native
    }
}
