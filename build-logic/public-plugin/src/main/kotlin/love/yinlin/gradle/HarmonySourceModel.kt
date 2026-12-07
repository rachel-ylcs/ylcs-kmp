@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi::class)

package love.yinlin.gradle

import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinBinaryCoordinates
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinBinaryDependency
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinClasspath
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinResolvedBinaryDependency
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinSourceDependency
import org.jetbrains.kotlin.gradle.idea.tcs.extras.isNativeDistribution
import org.jetbrains.kotlin.gradle.idea.tcs.extras.isNativeStdlib
import org.jetbrains.kotlin.gradle.idea.tcs.extras.klibExtra
import org.jetbrains.kotlin.gradle.plugin.ide.IdeDependencyResolver
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImportLogger
import org.jetbrains.kotlin.gradle.plugin.ide.IdeaKotlinSourceCoordinates as sourceCoordinates
import org.jetbrains.kotlin.gradle.plugin.ide.dependencyResolvers.resolveCInteropDependencies
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.sources.internal
import java.io.File
import java.util.concurrent.ConcurrentHashMap

internal fun Project.configureHarmonySourceModel(kotlin: KotlinMultiplatformExtension, workspace: File, cinteropNames: Set<String>) {
    for (suffix in listOf("Main", "Test")) {
        kotlin.sourceSets.maybeCreate("harmony$suffix").dependsOn(kotlin.sourceSets.getByName("common$suffix"))
    }

    // Use the OHOS libraries in the IDE without attaching these sources to a stock compiler target.
    val distribution = workspace.resolve("dist/klib")
    val platform = distribution.resolve("platform/ohos_arm64")
    val ide = IdeMultiplatformImport.instance(this)
    val importLogger = IdeMultiplatformImportLogger(logger)
    val platformDependencies by lazy {
        resolveCInteropDependencies(importLogger, platform.listFiles().orEmpty().toList()) + harmonyStdlib(distribution, importLogger)
    }
    val localDependencies by lazy {
        val localNames = cinteropNames + sourceSetCInteropNames(kotlin.sourceSets.getByName("harmonyMain"))
        val local = harmonyInterops().filter { it.nameWithoutExtension.removePrefix("$name-cinterop-") in localNames }
        resolveCInteropDependencies(importLogger, local)
    }
    val parentDependencies = ConcurrentHashMap<KotlinSourceSet, List<IdeaKotlinResolvedBinaryDependency>>()
    ide.registerDependencyResolver(
        IdeDependencyResolver { sourceSet ->
            val inherited = sourceSet.internal.dependsOnClosure.flatMap { parent ->
                parentDependencies.computeIfAbsent(parent) {
                    ide.resolveDependencies(it).filterIsInstance<IdeaKotlinResolvedBinaryDependency>()
                        .filter { library ->
                            library.binaryType == IdeaKotlinBinaryDependency.KOTLIN_COMPILE_BINARY_TYPE &&
                                library.coordinates?.group != "org.jetbrains.kotlin.native"
                        }
                }
            }
            val projectSources = harmonyProjectSources(sourceSet).map { sourceCoordinates(it) }
            val sourceDependencies = projectSources.map { coordinates ->
                IdeaKotlinSourceDependency(IdeaKotlinSourceDependency.Type.Regular, coordinates)
            }
            val dependencyInterops = projectSources.flatMap { coordinates ->
                rootProject.findProject(coordinates.project.projectPath)?.harmonyInterops().orEmpty()
            }
            platformDependencies + localDependencies + inherited + sourceDependencies +
                resolveCInteropDependencies(importLogger, dependencyInterops)
        },
        IdeMultiplatformImport.SourceSetConstraint { it.name == "harmonyMain" || it.name == "harmonyTest" },
        IdeMultiplatformImport.DependencyResolutionPhase.PostDependencyResolution,
    )
}

private fun Project.harmonyInterops(): List<File> {
    val projectDirectory = path.removePrefix(":").replace(':', '/')
    val output = rootDir.resolve("gradle/harmony/build/$projectDirectory/classes/kotlin/ohosArm64/main/cinterop")
    return output.listFiles().orEmpty().filter {
        it.name.startsWith("$name-cinterop-") && (it.extension == "klib" && it.isFile || it.resolve("default/manifest").isFile)
    }
}

private fun Project.harmonyStdlib(distribution: File, importLogger: IdeMultiplatformImportLogger): Set<IdeaKotlinResolvedBinaryDependency> {
    val stdlib = distribution.resolve("common/stdlib")
    if (!stdlib.resolve("default/manifest").isFile) return emptySet()
    val kotlinVersion = gradle.extensions.extraProperties.get("rachel.harmony.kotlin") as String
    val metadata = resolveCInteropDependencies(importLogger, listOf(stdlib))
        .filterIsInstance<IdeaKotlinResolvedBinaryDependency>().singleOrNull()?.klibExtra
    return setOf(
        IdeaKotlinResolvedBinaryDependency(
            binaryType = IdeaKotlinBinaryDependency.KOTLIN_COMPILE_BINARY_TYPE,
            classpath = IdeaKotlinClasspath(stdlib),
            coordinates = IdeaKotlinBinaryCoordinates(group = "org.jetbrains.kotlin.native", module = "stdlib", version = kotlinVersion),
        ).apply {
            isNativeDistribution = true
            isNativeStdlib = true
            klibExtra = metadata
        }
    )
}

private fun Project.harmonyProjectSources(sourceSet: KotlinSourceSet): Set<KotlinSourceSet> {
    val visited = mutableSetOf(path)
    val queue = ArrayDeque(harmonyProjectDependencies(sourceSet, includeImplementation = true))
    val sources = mutableSetOf<KotlinSourceSet>()
    while (queue.isNotEmpty()) {
        val projectPath = queue.removeFirst()
        if (!visited.add(projectPath)) continue
        val dependency = rootProject.findProject(projectPath) ?: continue
        val kotlin = dependency.extensions.findByType(KotlinMultiplatformExtension::class.java) ?: continue
        val harmonyMain = kotlin.sourceSets.findByName("harmonyMain")
        if (harmonyMain != null) sources.add(harmonyMain)
        val exported = harmonyMain ?: kotlin.sourceSets.findByName("commonMain") ?: continue
        queue.addAll(dependency.harmonyProjectDependencies(exported, includeImplementation = false))
    }
    return sources
}

private fun Project.harmonyProjectDependencies(sourceSet: KotlinSourceSet, includeImplementation: Boolean): List<String> =
    (sourceSet.internal.dependsOnClosure + sourceSet).flatMap { source ->
        val configurations = listOfNotNull(source.apiConfigurationName, source.implementationConfigurationName.takeIf { includeImplementation })
        configurations.flatMap { configuration ->
            this.configurations.getByName(configuration).dependencies.withType(ProjectDependency::class.java).map { it.path }
        }
    }
