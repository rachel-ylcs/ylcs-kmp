package love.yinlin.benchmark

import kotlinx.benchmark.gradle.BenchmarksExtension
import love.yinlin.gradle.RachelExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsTargetDsl
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmDependency
import org.jetbrains.kotlin.konan.target.HostManager

class BenchmarkPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        check(target.pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform"))
        check(target.pluginManager.hasPlugin("org.jetbrains.kotlinx.benchmark"))

        val suite = target.extensions.create("benchmarks", BenchmarkSuiteExtension::class.java, target)
        configureTargets(target)
        val kotlin = target.extensions.getByType<KotlinMultiplatformExtension>()
        registerBenchmarks(target, kotlin)
        configureRunners(target)
        target.afterEvaluate { applyPlatformSelection(target, suite, kotlin) }
        target.afterEvaluate { dropDeprecatedNpmScopes(target) }
    }

    private fun configureTargets(project: Project) {
        project.extensions.getByType<RachelExtension>().multiplatform {
            iosTarget = false
            webBrowser = false
            webNodeJs = true

            // Keep the host benchmark available when Native Compose is disabled.
            kotlin {
                when (HostManager.host.name) {
                    "mingw_x64" -> mingwX64()
                    "linux_x64" -> linuxX64()
                    "macos_arm64" -> macosArm64()
                    else -> Unit
                }
            }
        }
    }

    private fun configureRunners(project: Project) {
        project.tasks.register("jvmBenchmark") {
            group = "benchmark"
            description = "Run the desktop JVM benchmarks"
            dependsOn("desktopBenchmark")
        }
    }

    private fun registerBenchmarks(project: Project, kotlin: KotlinMultiplatformExtension) {
        val catalog = project.extensions.getByType<VersionCatalogsExtension>().named("libs")
        val runtime = catalog.findLibrary("kotlinx-benchmark-runtime").orElseThrow().get()
        project.dependencies.add("commonMainImplementation", runtime)

        val benchmark = project.extensions.getByType<BenchmarksExtension>()
        kotlin.targets.all {
            if (benchmarkPlatform != null) benchmark.targets.create(name)
        }

        val className = project.providers.gradleProperty("rachel.benchmark.class").orNull?.trim()?.takeIf { it.isNotEmpty() }
        if (className != null) {
            val classPattern = buildString {
                for (char in className) {
                    if (char in "\\.^$|?*+()[]{}") append('\\')
                    append(char)
                }
            }
            val prefix = if ('.' in className) "^(${classPattern.substringAfterLast('.')}[.])?" else "(^|[.])"
            benchmark.configurations.configureEach { include("$prefix$classPattern[.][^.]+$") }
        }
    }

    private fun applyPlatformSelection(project: Project, suite: BenchmarkSuiteExtension, kotlin: KotlinMultiplatformExtension) {
        val targets = kotlin.targets.mapNotNull { target -> target.benchmarkPlatform?.let { target to it } }
        for (group in suite.groups) {
            val enabled = targets.filter { (_, platform) -> group.enabledOn(platform) }
            if (enabled.size == targets.size) addDependencies(project, ["commonMain"], group)
            else {
                val sourceSets = enabled.map { (target, _) -> target.compilations.getByName("main").defaultSourceSet.name }
                addDependencies(project, sourceSets, group)
            }
        }

        val disabledTargets = targets.filterNot { (_, platform) -> suite.enabledOn(platform) }.map { (target, _) -> target.name }
        disableBenchmarks(project, disabledTargets)
    }

    private fun disableBenchmarks(project: Project, targets: List<String>) {
        if (targets.isEmpty()) return

        project.tasks.configureEach {
            val disabled = targets.any { target ->
                name.startsWith(target) && name.contains("Benchmark")
            }
            if (disabled) enabled = false
        }
    }

    /**
     * kotlinx-benchmark 在以 JS 基准编译的源集上注入 implementation(npm(...)) / runtimeOnly(npm(...)).
     * 因此移除挂在 Gradle 依赖作用域上的副本不会丢掉依赖，只是去掉了这份重复且过时的声明
     */
    @Suppress("DEPRECATION")
    private fun dropDeprecatedNpmScopes(project: Project) {
        val kotlin = project.extensions.getByType<KotlinMultiplatformExtension>()
        val js = kotlin.targets.findByName("js") as? KotlinJsTargetDsl ?: return
        for (compilation in js.compilations) {
            if (!compilation.name.endsWith("Benchmark")) continue

            val sourceSet = compilation.defaultSourceSet
            val scopeNames = [
                sourceSet.apiConfigurationName,
                sourceSet.implementationConfigurationName,
                sourceSet.compileOnlyConfigurationName,
                sourceSet.runtimeOnlyConfigurationName,
            ]

            for (scopeName in scopeNames) {
                val configuration = project.configurations.findByName(scopeName) ?: continue
                for (dependency in configuration.dependencies.withType(NpmDependency::class.java)) {
                    configuration.dependencies.remove(dependency)
                }
            }
        }
    }

    private val KotlinTarget.benchmarkPlatform: BenchmarkPlatform?
        get() = when (platformType) {
            KotlinPlatformType.jvm -> BenchmarkPlatform.Jvm
            KotlinPlatformType.js, KotlinPlatformType.wasm -> BenchmarkPlatform.Web
            KotlinPlatformType.native -> BenchmarkPlatform.Native
            else -> null
        }

    private fun addDependencies(project: Project, sourceSets: List<String>, group: BenchmarkModuleGroup) {
        for (sourceSet in sourceSets) {
            for (dependency in group.dependencies) {
                project.dependencies.add("${sourceSet}Implementation", dependency)
            }
        }
    }
}
