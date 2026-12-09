@file:OptIn(org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi::class)

package love.yinlin.harmonybridge

import org.gradle.api.Project
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinProjectCoordinates
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinSourceDependency
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import java.io.File

fun Project.configureHarmonyIdeaSourceRoots() {
    val mainBuild = gradle.parent ?: return

    gradle.projectsEvaluated {
        val mainRoot = mainBuild.rootProject
        val harmonyProjects = subprojects.filter { project ->
            project.path.startsWith(":ylcs-module:") || project.path.startsWith(":ylcs-app:")
        }
        val roots = mutableMapOf<String, Map<String, Provider<Set<File>>>>()

        for (project in harmonyProjects) {
            val kotlin = project.extensions.findByType(KotlinMultiplatformExtension::class.java) ?: continue
            roots[project.path] = kotlin.sourceSets.filter { sourceSet ->
                !sourceSet.name.startsWith("harmony") && !sourceSet.name.startsWith("ohosArm64")
            }.associate { sourceSet ->
                val kotlinRoots = sourceSet.kotlin.srcDirs
                val resourceRoots = sourceSet.resources.srcDirs
                val ownedByMain = project.providers.provider {
                    val primary = mainRoot.findProject(project.path)
                    if (primary == null || primary.projectDir != project.projectDir) emptySet()
                    else {
                        @Suppress("UNCHECKED_CAST")
                        val primaryRoots = primary.extensions.extraProperties.properties["rachel.harmony.ideaSourceRoots"] as? Map<String, Set<File>>
                        primaryRoots?.get(sourceSet.name).orEmpty().intersect(kotlinRoots + resourceRoots)
                    }
                }
                project.usePrimaryRoots(sourceSet.kotlin, kotlinRoots, ownedByMain)
                project.usePrimaryRoots(sourceSet.resources, resourceRoots, ownedByMain)
                sourceSet.name to ownedByMain
            }
        }

        for (project in harmonyProjects) {
            if (project.path !in roots) continue
            val harmonyBuildPath = project.rootProject.buildTreePath
            IdeMultiplatformImport.instance(project).registerDependencyTransformer(
                { _, dependencies ->
                    val result = dependencies.toMutableSet()
                    for (dependency in dependencies.filterIsInstance<IdeaKotlinSourceDependency>()) {
                        val coordinates = dependency.coordinates
                        val target = coordinates.project
                        if (target.buildPath != harmonyBuildPath) continue
                        val primaryRoots = roots[target.projectPath]?.get(coordinates.sourceSetName)
                        if (primaryRoots?.get().isNullOrEmpty()) continue
                        // Keep the OHOS dependency and inherit the source files owned by the main build.
                        val primary = IdeaKotlinProjectCoordinates(mainRoot.buildTreePath, mainRoot.name, target.projectPath, target.projectName)
                        result.add(dependency.copy(coordinates = coordinates.copy(project = primary)))
                    }
                    result
                },
                IdeMultiplatformImport.SourceSetConstraint.unconstrained,
                IdeMultiplatformImport.DependencyTransformationPhase.PostDependencyTransformationPhase,
            )
        }
    }
}

private fun Project.usePrimaryRoots(sources: SourceDirectorySet, roots: Set<File>, ownedByMain: Provider<Set<File>>) {
    if (roots.isEmpty()) return
    // The Harmony model still carries its platform dependencies and source-set hierarchy.
    sources.setSrcDirs(listOf(providers.provider { roots - ownedByMain.get() }))
}
