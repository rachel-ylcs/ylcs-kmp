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
import org.jetbrains.kotlin.gradle.plugin.sources.internal
import java.io.File

internal fun Project.configureHarmonySourceModel(kotlin: KotlinMultiplatformExtension, workspace: File) {
    for (suffix in listOf("Main", "Test")) {
        kotlin.sourceSets.maybeCreate("harmony$suffix").dependsOn(kotlin.sourceSets.getByName("common$suffix"))
    }

    // Use the OHOS libraries in the IDE without attaching these sources to a stock compiler target.
    val platform = workspace.resolve("dist/klib/platform/ohos_arm64")
    val ide = IdeMultiplatformImport.instance(this)
    ide.registerDependencyResolver(
        IdeDependencyResolver { sourceSet ->
            val inherited = sourceSet.internal.dependsOnClosure.flatMap { parent ->
                ide.resolveDependencies(parent).filterIsInstance<IdeaKotlinResolvedBinaryDependency>()
                    .filter { library ->
                        library.binaryType == IdeaKotlinBinaryDependency.KOTLIN_COMPILE_BINARY_TYPE &&
                            library.coordinates?.group != "org.jetbrains.kotlin.native"
                    }
            }
            resolveCInteropDependencies(IdeMultiplatformImportLogger(logger), platform.listFiles().orEmpty().asIterable()) + inherited
        },
        IdeMultiplatformImport.SourceSetConstraint { it.name == "harmonyMain" || it.name == "harmonyTest" },
        IdeMultiplatformImport.DependencyResolutionPhase.PostDependencyResolution,
    )
}
