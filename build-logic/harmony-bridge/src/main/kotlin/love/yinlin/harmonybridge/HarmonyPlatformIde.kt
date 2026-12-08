@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi::class)

package love.yinlin.harmonybridge

import love.yinlin.nativeide.HarmonyIdeDistribution
import love.yinlin.nativeide.configureNativeForwardDeclarationsIde
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinResolvedBinaryDependency
import org.jetbrains.kotlin.gradle.idea.tcs.extras.isNativeStdlib
import org.jetbrains.kotlin.gradle.idea.tcs.extras.klibExtra
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import java.io.File

fun Project.configureHarmonyPlatformIde(workspace: File) {
    val distribution = HarmonyIdeDistribution(this, workspace)
    IdeMultiplatformImport.instance(this).registerDependencyTransformer(
        { sourceSet, dependencies ->
            val result = dependencies.mapTo(linkedSetOf()) { dependency ->
                if (dependency is IdeaKotlinResolvedBinaryDependency && dependency.isNativeStdlib && distribution.stdlibFile in dependency.classpath) {
                    distribution.stdlib ?: dependency
                }
                else dependency
            }
            if (sourceSet.name in HarmonyIdeSourceSets) {
                val imported = result.filterIsInstance<IdeaKotlinResolvedBinaryDependency>()
                    .mapNotNullTo(mutableSetOf()) { it.klibExtra?.uniqueName }
                result.addAll(distribution.platformLibraries.filter { it.klibExtra?.uniqueName !in imported })
            }
            result
        },
        IdeMultiplatformImport.SourceSetConstraint.unconstrained,
        IdeMultiplatformImport.DependencyTransformationPhase.PostDependencyTransformationPhase,
    )
    configureNativeForwardDeclarationsIde()
}

private val HarmonyIdeSourceSets = setOf("harmonyMain", "harmonyTest", "ohosArm64Main", "ohosArm64Test")
