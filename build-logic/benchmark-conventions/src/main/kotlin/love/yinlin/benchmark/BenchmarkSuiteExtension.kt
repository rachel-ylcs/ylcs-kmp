package love.yinlin.benchmark

import kotlinx.benchmark.gradle.BenchmarkConfiguration
import kotlinx.benchmark.gradle.BenchmarksExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType

open class BenchmarkSuiteExtension internal constructor(private val project: Project) {
    internal val groups: MutableList<BenchmarkModuleGroup> = []

    var jvm: Boolean = true
    var web: Boolean = true
    var native: Boolean = true

    fun module(vararg dependencies: Any, jvm: Boolean = true, web: Boolean = true, native: Boolean = true) {
        groups += BenchmarkModuleGroup(dependencies.toList(), jvm, web, native)
    }

    fun profile(block: BenchmarkConfiguration.() -> Unit) = configure("main", block)

    fun smoke(block: BenchmarkConfiguration.() -> Unit) = configure("smoke", block)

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
