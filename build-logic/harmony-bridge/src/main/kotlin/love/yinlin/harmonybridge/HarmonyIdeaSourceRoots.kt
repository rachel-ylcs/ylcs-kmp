@file:OptIn(ExternalKotlinTargetApi::class)
package love.yinlin.harmonybridge

import com.android.kotlin.multiplatform.ide.models.serialization.androidSourceSetKey
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.SourceSetContainer
import org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinProjectArtifactDependency
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinSourceCoordinates
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinSourceDependency
import org.jetbrains.kotlin.gradle.idea.tcs.extras.artifactsClasspath
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import java.io.File

@Suppress("UnstableApiUsage")
fun Project.configureHarmonyIdeaSourceRoots(contentRoot: File) {
    val mainBuild = gradle.parent ?: return
    val kotlin = extensions.getByType(KotlinMultiplatformExtension::class.java)
    val importer = IdeMultiplatformImport.instance(this)
    val mainRoot = mainBuild.rootProject
    val mainBuildPath = mainRoot.buildTreePath
    val harmonyBuildPath = rootProject.buildTreePath

    pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
        val primary = mainRoot.findProject(path) ?: return@withPlugin
        if (primary.projectDir == projectDir) redirectAndroidIdeaManifests(importer, primary, contentRoot)
    }

    importer.registerImportAction {
        val primary = mainRoot.findProject(path) ?: return@registerImportAction
        if (primary.projectDir != projectDir) return@registerImportAction
        val javaSources = extensions.findByType(SourceSetContainer::class.java)
        val moved = kotlin.sourceSets.filter { sourceSet ->
            !sourceSet.name.startsWith("harmony") && !sourceSet.name.startsWith("ohosArm64")
        }.associate { sourceSet ->
            val java = javaSources?.findByName(sourceSet.name)
            val directories = listOfNotNull(sourceSet.kotlin, sourceSet.resources, java?.java, java?.resources).distinct()
            val original = directories.associateWith { it.srcDirs }
            val ownedByMain = providers.provider {
                primary.ideaSourceRoots(sourceSet.name).intersect(original.values.flatten().toSet())
            }
            for ((sources, roots) in original) {
                if (roots.isNotEmpty()) sources.setSrcDirs(listOf(providers.provider { roots - ownedByMain.get() }))
            }
            sourceSet.name to ownedByMain
        }
        extensions.extraProperties.set("rachel.harmony.ideaMovedRoots", moved)
    }

    importer.registerDependencyTransformer(
        { sourceSet, dependencies ->
            val belongsToHarmony = kotlin.targets.findByName("ohosArm64")?.compilations?.any { sourceSet in it.allKotlinSourceSets } == true
            val primary = mainRoot.findProject(path)?.takeIf { it.projectDir == projectDir }
            val inheritsPrimarySourceSet = !belongsToHarmony && primary?.hasIdeaSourceSet(sourceSet.name) == true
            val result = dependencies.toMutableSet()
            for (dependency in dependencies) {
                val target = when (dependency) {
                    is IdeaKotlinSourceDependency -> dependency.coordinates.project
                    is IdeaKotlinProjectArtifactDependency -> dependency.coordinates
                    else -> continue
                }
                if (target.buildPath != harmonyBuildPath) continue
                val owner = rootProject.findProject(target.projectPath) ?: continue
                // Keep the OHOS dependency and inherit the source files owned by the main build.
                val primaryCoordinates = target.copy(
                    buildName = mainBuildPath.substringAfterLast(':').ifEmpty { ":" },
                    buildPath = mainBuildPath,
                )
                @Suppress("REDUNDANT_ELSE_IN_WHEN")
                when (dependency) {
                    is IdeaKotlinSourceDependency -> {
                        val coordinates = dependency.coordinates
                        if (owner.ideaMovedRoots(coordinates.sourceSetName).isNotEmpty()) {
                            result.add(dependency.copy(coordinates = coordinates.copy(project = primaryCoordinates)))
                        }
                        // IDEA imports the declared hierarchy separately, so a platform mirror
                        // must see the original leaf and its inherited actual declarations.
                        if (inheritsPrimarySourceSet && target.projectPath == path &&
                            dependency.type == IdeaKotlinSourceDependency.Type.DependsOn) {
                            result.add(dependency.copy(coordinates = IdeaKotlinSourceCoordinates(primaryCoordinates, sourceSet.name)))
                        }
                    }
                    is IdeaKotlinProjectArtifactDependency -> {
                        // IDEA expands project artifacts to OHOS source sets only after Gradle exports this model.
                        for (name in owner.harmonyArtifactSourceSets(dependency)) {
                            if (owner.ideaMovedRoots(name).isNotEmpty()) {
                                result.add(IdeaKotlinSourceDependency(dependency.type, IdeaKotlinSourceCoordinates(primaryCoordinates, name)))
                            }
                        }
                    }
                    else -> Unit
                }
            }
            result
        },
        IdeMultiplatformImport.SourceSetConstraint.unconstrained,
        IdeMultiplatformImport.DependencyTransformationPhase.PostDependencyTransformationPhase,
    )
}

private fun Project.harmonyArtifactSourceSets(dependency: IdeaKotlinProjectArtifactDependency): List<String> {
    val kotlin = extensions.findByType(KotlinMultiplatformExtension::class.java) ?: return emptyList()
    val target = kotlin.targets.findByName("ohosArm64") ?: return emptyList()
    val compilation = target.compilations.findByName("main") ?: return emptyList()
    val outgoing = configurations.findByName(target.apiElementsConfigurationName)?.outgoing ?: return emptyList()
    val artifacts = outgoing.artifacts.map { it.file } + outgoing.variants.flatMap { variant -> variant.artifacts.map { it.file } }
    if (artifacts.none { it in dependency.artifactsClasspath }) return emptyList()
    return compilation.allKotlinSourceSets.map { it.name }
}

private fun Project.ideaMovedRoots(sourceSet: String): Set<File> {
    @Suppress("UNCHECKED_CAST")
    val moved = extensions.extraProperties.properties["rachel.harmony.ideaMovedRoots"] as? Map<String, Provider<Set<File>>>
    return moved?.get(sourceSet)?.get().orEmpty()
}

private fun Project.redirectAndroidIdeaManifests(importer: IdeMultiplatformImport, primary: Project, contentRoot: File) {
    importer.registerDependencyEffect(
        { sourceSet, _ ->
            val model = sourceSet.extras[androidSourceSetKey] ?: return@registerDependencyEffect
            val provider = model.sourceProvider
            if (!provider.hasManifestFile() || primary.ideaSourceRoots(sourceSet.name).isEmpty()) return@registerDependencyEffect

            val manifest = File(provider.manifestFile.absolutePath).toPath()
            val projectPath = projectDir.toPath()
            if (!manifest.startsWith(projectPath)) return@registerDependencyEffect

            // The Android importer treats the manifest path as a content root even if the file is absent.
            val ideaManifest = contentRoot.resolve(projectPath.relativize(manifest).toString())
            sourceSet.extras[androidSourceSetKey] = model.toBuilder().setSourceProvider(
                provider.toBuilder().setManifestFile(provider.manifestFile.toBuilder().setAbsolutePath(ideaManifest.absolutePath))
            ).build()
        },
        IdeMultiplatformImport.SourceSetConstraint.unconstrained,
    )
}

private fun Project.ideaSourceRoots(): Map<String, Set<File>> {
    @Suppress("UNCHECKED_CAST")
    val roots = extensions.extraProperties.properties["rachel.harmony.ideaSourceRoots"] as? Provider<Map<String, Set<File>>>
    return roots?.get().orEmpty()
}

private fun Project.ideaSourceRoots(sourceSet: String): Set<File> = ideaSourceRoots()[sourceSet].orEmpty()

private fun Project.hasIdeaSourceSet(sourceSet: String): Boolean = sourceSet in ideaSourceRoots()
