@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package love.yinlin.harmonybridge

import org.gradle.api.Project
import org.jetbrains.kotlin.commonizer.LeafCommonizerTarget
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinResolvedBinaryDependency
import org.jetbrains.kotlin.gradle.idea.tcs.extras.sourcesClasspath
import org.jetbrains.kotlin.gradle.plugin.ide.dependencyResolvers.resolveNativeDistributionLibraryForIde
import java.io.File

internal class HarmonyIdeDistribution(project: Project, workspace: File) {
    private val target = LeafCommonizerTarget("ohos_arm64")
    private val version = project.gradle.extensions.extraProperties.get("rachel.harmony.kotlin") as String
    private val logger = project.logger
    private val klibs = workspace.resolve("dist/klib")
    val stdlibFile = klibs.resolve("common/stdlib")

    // The standard isNativeStdlib flag gives all Native stdlibs one IDEA library name.
    // Keep the OHOS distribution identifiable when the import also includes stock Native targets.
    val stdlib by lazy {
        library(stdlibFile)?.apply {
            sourcesClasspath += workspace.resolve("dist/sources").listFiles().orEmpty().filter { it.name.startsWith("kotlin") }
        }
    }
    val platformLibraries by lazy { klibs.resolve("platform/ohos_arm64").listFiles().orEmpty().mapNotNull(::library) }

    private fun library(file: File): IdeaKotlinResolvedBinaryDependency? {
        if (!file.resolve("default/manifest").isFile && !(file.isFile && file.extension == "klib")) return null
        return resolveNativeDistributionLibraryForIde(file, target, version, logger)
    }
}
