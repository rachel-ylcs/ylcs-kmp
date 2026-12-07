@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi::class)

package love.yinlin.gradle

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinBinaryDependency
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinResolvedBinaryDependency
import org.jetbrains.kotlin.gradle.plugin.ide.IdeDependencyResolver
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImportLogger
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
    val platform = workspace.resolve("dist/klib/platform/ohos_arm64")
    val ide = IdeMultiplatformImport.instance(this)
    val platformDependencies by lazy {
        val projectDirectory = path.removePrefix(":").replace(':', '/')
        val builtInterops = rootDir.resolve("gradle/harmony/build/$projectDirectory/classes/kotlin/ohosArm64/main/cinterop")
        val localNames = cinteropNames + sourceSetCInteropNames(kotlin.sourceSets.getByName("harmonyMain"))
        val local = localNames.map { builtInterops.resolve("$name-cinterop-$it") }
            .filter { it.resolve("default/manifest").isFile }
        resolveCInteropDependencies(IdeMultiplatformImportLogger(logger), platform.listFiles().orEmpty().toList() + local)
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
            platformDependencies + inherited
        },
        IdeMultiplatformImport.SourceSetConstraint { it.name == "harmonyMain" || it.name == "harmonyTest" },
        IdeMultiplatformImport.DependencyResolutionPhase.PostDependencyResolution,
    )
}
