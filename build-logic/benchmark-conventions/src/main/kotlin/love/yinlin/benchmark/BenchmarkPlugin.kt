package love.yinlin.benchmark

import kotlinx.benchmark.gradle.BenchmarksExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsTargetDsl
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmDependency

class BenchmarkPlugin : Plugin<Project> {
    private var nativeTarget: String? = null

    override fun apply(target: Project) {
        check(target.pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform"))
        check(target.pluginManager.hasPlugin("org.jetbrains.kotlinx.benchmark"))

        val suite = target.extensions.create("benchmarks", BenchmarkSuiteExtension::class.java, target)
        declareTargets(target, target.extensions.getByType())
        registerBenchmarks(target)
        target.afterEvaluate { applyPlatformSelection(target, suite) }
        target.afterEvaluate { dropDeprecatedNpmScopes(target) }
    }

    private fun declareTargets(project: Project, kotlin: KotlinMultiplatformExtension) {
        val languageFeatures = project.providers.gradleProperty("rachel.kotlin.compilerArgs").orNull
        if (languageFeatures != null) {
            val args = languageFeatures.split(',').filter(String::isNotEmpty)
            kotlin.compilerOptions.freeCompilerArgs.addAll(args)
        }

        kotlin.jvm()
        kotlin.js { nodejs() }
        kotlin.wasmJs { nodejs() }
        nativeTarget = hostNativeTarget(kotlin)
    }

    private fun registerBenchmarks(project: Project) {
        val catalog = project.extensions.getByType<VersionCatalogsExtension>().named("libs")
        val runtime = catalog.findLibrary("kotlinx-benchmark-runtime").orElseThrow().get()
        project.dependencies.add("commonMainImplementation", runtime)

        val benchmark = project.extensions.getByType<BenchmarksExtension>()
        for (name in allTargetNames()) benchmark.targets.create(name)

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

    private fun applyPlatformSelection(project: Project, suite: BenchmarkSuiteExtension) {
        val platforms = createdPlatforms()
        for (group in suite.groups) {
            val enabled = platforms.filter { group.enabledOn(it) }
            if (enabled.size == platforms.size) addDependencies(project, ["commonMain"], group)
            else {
                for (platform in enabled) addDependencies(project, sourceSetsOf(platform), group)
            }
        }

        val enabledNames = platforms.filter { suite.enabledOn(it) }.flatMap { targetNamesOf(it) }
        disableBenchmarks(project, allTargetNames().filterNot { it in enabledNames })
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

    private fun createdPlatforms(): List<BenchmarkPlatform> {
        val platforms: MutableList<BenchmarkPlatform> = [BenchmarkPlatform.Jvm, BenchmarkPlatform.Web]
        if (nativeTarget != null) platforms += BenchmarkPlatform.Native
        return platforms
    }

    private fun sourceSetsOf(platform: BenchmarkPlatform): List<String> = when (platform) {
        BenchmarkPlatform.Jvm -> ["jvmMain"]
        BenchmarkPlatform.Web -> ["jsMain", "wasmJsMain"]
        BenchmarkPlatform.Native -> ["${nativeTarget}Main"]
    }

    private fun targetNamesOf(platform: BenchmarkPlatform): List<String> = when (platform) {
        BenchmarkPlatform.Jvm -> ["jvm"]
        BenchmarkPlatform.Web -> ["js", "wasmJs"]
        BenchmarkPlatform.Native -> [nativeTarget ?: "mingwX64"]
    }

    private fun allTargetNames(): List<String> = createdPlatforms().flatMap { targetNamesOf(it) }

    private fun hostNativeTarget(kotlin: KotlinMultiplatformExtension): String? {
        val os = System.getProperty("os.name").lowercase()
        return when {
            os.contains("win") -> {
                kotlin.mingwX64()
                "mingwX64"
            }
            os.contains("mac") -> {
                kotlin.macosArm64()
                "macosArm64"
            }
            os.contains("linux") -> {
                kotlin.linuxX64()
                "linuxX64"
            }
            else -> null
        }
    }

    private fun addDependencies(project: Project, sourceSets: List<String>, group: BenchmarkModuleGroup) {
        for (sourceSet in sourceSets) {
            for (dependency in group.dependencies) {
                project.dependencies.add("${sourceSet}Implementation", dependency)
            }
        }
    }
}
