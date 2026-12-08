@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi::class)

package love.yinlin.harmonybridge

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinResolvedBinaryDependency
import org.jetbrains.kotlin.gradle.idea.tcs.extras.isNativeDistribution
import org.jetbrains.kotlin.gradle.idea.tcs.extras.klibExtra
import org.jetbrains.kotlin.gradle.plugin.ide.IdeDependencyTransformer
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImportLogger
import org.jetbrains.kotlin.gradle.plugin.ide.dependencyResolvers.resolveCInteropDependencies
import java.io.File

fun Project.configureHarmonyPlatformIde(workspace: File) {
    val platform = workspace.resolve("dist/klib/platform/ohos_arm64")
    val platformLibraries by lazy {
        resolveCInteropDependencies(IdeMultiplatformImportLogger(logger), platform.listFiles().orEmpty().toList())
            .filterIsInstance<IdeaKotlinResolvedBinaryDependency>()
            .onEach { it.isNativeDistribution = true }
    }
    IdeMultiplatformImport.instance(this).registerDependencyTransformer(
        IdeDependencyTransformer { _, dependencies ->
            // IDEA can miss the leaf distribution libraries when it does not know OHOS as a Konan target.
            val imported = dependencies.filterIsInstance<IdeaKotlinResolvedBinaryDependency>()
                .mapNotNullTo(mutableSetOf()) { it.klibExtra?.uniqueName }
            dependencies + platformLibraries.filter { library ->
                val name = library.klibExtra?.uniqueName
                name != null && name !in imported
            }
        },
        IdeMultiplatformImport.SourceSetConstraint {
            it.name == "harmonyMain" || it.name == "harmonyTest" || it.name == "ohosArm64Main" || it.name == "ohosArm64Test"
        },
        IdeMultiplatformImport.DependencyTransformationPhase.PostDependencyTransformationPhase,
    )
}
