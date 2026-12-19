@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package love.yinlin.gradle

import love.yinlin.gradle.task.AppendNativeResourceObjects
import love.yinlin.gradle.task.CollectNativeResourcesTask
import love.yinlin.gradle.task.CompileNativeResourcesTask
import love.yinlin.gradle.task.GenerateNativeResourcesTask
import love.yinlin.gradle.task.NativeResourceSource
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Usage
import org.gradle.api.tasks.PathSensitivity
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.internal.properties.nativeProperties
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinPluginLifecycle.Stage
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.launchInStage
import org.jetbrains.kotlin.gradle.plugin.mpp.Framework
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.StaticLibrary
import org.jetbrains.kotlin.gradle.targets.native.internal.KotlinNativeDownloadTask
import org.jetbrains.kotlin.konan.target.HostManager
import java.io.File

private const val ResourceUsage = "rachel-native-resources"
private val ResourceTarget = Attribute.of("love.yinlin.native-resources.target", String::class.java)

class NativeResourcesOptions {
    var compress: Boolean = false
}

@Suppress("UnstableApiUsage")
internal fun Project.registerNativeResources(extension: KotlinMultiplatformExtension, options: NativeResourcesOptions) {
    val output = layout.buildDirectory.dir("nativeResources")
    val targets = extension.targets.withType(KotlinNativeTarget::class.java)

    launchInStage(Stage.AfterFinaliseRefinesEdges) {
        val usage = objects.named<Usage>(ResourceUsage)
        for (target in targets) {
            val compilation = target.compilations.getByName(KotlinCompilation.MAIN_COMPILATION_NAME)
            val targetName = target.name
            val taskPrefix = targetName.replaceFirstChar(Char::uppercase)
            val targetOutput = output.map { it.dir(targetName) }
            val konanName = target.konanTarget.name
            val sources = compilation.allKotlinSourceSets.sortedBy { it.name }.map { sourceSet ->
                NativeResourceSource(
                    sourceSet.name,
                    sourceSet.resourceAncestors(),
                    fileTree(layout.projectDirectory.dir("src/${sourceSet.name}/resources")),
                )
            }
            val collect = tasks.register<CollectNativeResourcesTask>("collect${taskPrefix}NativeResources") {
                resourceSources.set(sources)
                compress.set(options.compress)
                outputDirectory.set(targetOutput.map { it.dir("own") })
            }
            configurations.consumable("${targetName}RachelNativeResourcesElements") {
                attributes {
                    attribute(Usage.USAGE_ATTRIBUTE, usage)
                    attribute(ResourceTarget, konanName)
                }
                outgoing.artifact(collect.flatMap { it.outputDirectory })
            }
            val dependencies = configurations.getByName(compilation.compileDependencyConfigurationName)
                .incoming.artifactView {
                    withVariantReselection()
                    isLenient = true
                    componentFilter { it is ProjectComponentIdentifier }
                    attributes {
                        attribute(Usage.USAGE_ATTRIBUTE, usage)
                        attribute(ResourceTarget, konanName)
                    }
                }.files
            val generate = tasks.register<GenerateNativeResourcesTask>("generate${taskPrefix}NativeResources") {
                ownResources.set(collect.flatMap { it.outputDirectory })
                dependencyResources.from(dependencies)
                mergedResources.set(targetOutput.map { it.dir("merged") })
                nativeDirectory.set(targetOutput.map { it.dir("native") })
            }

            val host = HostManager.host.name
            val konanData = nativeProperties.konanDataDir.orElse(File(System.getProperty("user.home"), ".konan"))
            val archiveLocation = targetOutput.map { it.file("lib/librachel_resources.a") }
            val compile = tasks.register<CompileNativeResourcesTask>("compile${taskPrefix}NativeResources") {
                val distribution = tasks.named<KotlinNativeDownloadTask>("downloadKotlinNativeDistribution")
                dependsOn(distribution)
                inputsDirectory.set(generate.flatMap { it.nativeDirectory })
                konanProperties.set(distribution.flatMap { it.konanHome.file("konan/konan.properties") })
                konanDataDirectory.set(layout.dir(konanData))
                konanHost.set(host)
                konanTarget.set(konanName)
                archiveFile.set(archiveLocation)
                objectDirectory.set(targetOutput.map { it.dir("objects") })
            }
            target.binaries.configureEach {
                val staticOutput = when (this) {
                    is StaticLibrary -> outputFile
                    is Framework -> if (isStatic) outputFile.resolve(baseName) else null
                    else -> null
                }
                if (staticOutput == null) {
                    linkerOpts(archiveLocation.get().asFile.absolutePath)
                    linkTaskProvider.configure {
                        inputs.file(compile.flatMap { it.archiveFile })
                            .withPropertyName("embeddedResourceArchive").withPathSensitivity(PathSensitivity.NONE)
                    }
                }
                else {
                    val append = objects.newInstance<AppendNativeResourceObjects>().apply {
                        outputArchive.fileValue(staticOutput)
                        objectsDirectory.set(compile.flatMap { it.objectDirectory })
                        konanProperties.set(compile.flatMap { it.konanProperties })
                        konanDataDirectory.set(compile.flatMap { it.konanDataDirectory })
                        konanHost.set(HostManager.host.name)
                    }
                    linkTaskProvider.configure {
                        inputs.dir(append.objectsDirectory)
                            .withPropertyName("embeddedResourceObjects").withPathSensitivity(PathSensitivity.RELATIVE)
                        doLast("appendNativeResourceObjects", append)
                    }
                }
            }
        }
    }
}

private fun KotlinSourceSet.resourceAncestors(): Set<String> = buildSet {
    val remaining = ArrayDeque(dependsOn)
    while (remaining.isNotEmpty()) {
        val sourceSet = remaining.removeFirst()
        if (add(sourceSet.name)) remaining.addAll(sourceSet.dependsOn)
    }
}
