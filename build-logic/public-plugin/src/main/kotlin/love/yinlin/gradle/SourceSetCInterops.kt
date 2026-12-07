package love.yinlin.gradle

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import java.io.File

private fun Project.sourceSetCInteropDefinitions(sourceSets: Iterable<KotlinSourceSet>): Map<String, File> {
    val definitions = linkedMapOf<String, File>()
    for (sourceSet in sourceSets.sortedBy { it.name }) {
        val directory = file("src/${sourceSet.name}/cinterop")
        val files = directory.listFiles().orEmpty().filter { it.isFile && it.extension == "def" }.sortedBy { it.name }
        for (definition in files) {
            val name = definition.nameWithoutExtension
            val previous = definitions.putIfAbsent(name, definition)
            require(previous == null) {
                "Duplicate cinterop '$name' in $path: ${previous?.relativeTo(projectDir)} and ${definition.relativeTo(projectDir)}"
            }
        }
    }
    return definitions
}

internal fun Project.sourceSetCInteropNames(sourceSet: KotlinSourceSet): Set<String> {
    val parents = linkedSetOf(sourceSet)
    val remaining = ArrayDeque(sourceSet.dependsOn)
    while (remaining.isNotEmpty()) {
        val parent = remaining.removeFirst()
        if (parents.add(parent)) remaining.addAll(parent.dependsOn)
    }
    return sourceSetCInteropDefinitions(parents).keys
}

internal fun Project.configureSourceSetCInterops(target: KotlinNativeTarget) {
    val compilation = target.compilations.getByName("main")
    for ((name, definition) in sourceSetCInteropDefinitions(compilation.allKotlinSourceSets)) {
        val interop = compilation.cinterops.maybeCreate(name)
        interop.definitionFile.convention(layout.projectDirectory.file(definition.relativeTo(projectDir).invariantSeparatorsPath))
        interop.includeDirs(definition.parentFile)
        val cpp = definition.parentFile.resolveSibling("cpp")
        if (cpp.isDirectory) interop.includeDirs(cpp)
    }
}
