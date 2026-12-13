package love.yinlin.adaptation

import org.gradle.api.initialization.Settings
import java.io.File

private val harmonyOptIn = Regex("(?m)^\\s*harmonyTarget\\s*=\\s*true\\s*(?://[^\\r\\n]*)?$")
private val scriptCommentsAndStrings = Regex("/\\*[\\s\\S]*?\\*/|\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\r\\n])*\"|//[^\\r\\n]*")

fun declaresHarmonyTarget(source: String): Boolean = harmonyOptIn.containsMatchIn(scriptCommentsAndStrings.replace(source, ""))

@Suppress("UnstableApiUsage")
fun Settings.includeHarmonyProjects(repository: File, requestedProjects: Set<String>? = null): List<String> {
    val base = layout.settingsDirectory.dir(repository.relativeTo(settingsDir).path)
    val scripts = base.asFileTree.matching {
        include("ylcs-module/**/build.gradle.kts", "ylcs-app/**/build.gradle.kts")
        exclude("**/build/**", "**/.*/*", "**/src/**", "**/hap/**", "**/outputs/**", "**/work/**")
    }
    val scriptsByProject = scripts.files.sortedBy(File::getPath).associate { script ->
        val relative = script.relativeTo(repository).invariantSeparatorsPath
        ":${relative.substringBeforeLast('/').replace('/', ':')}" to providers.fileContents(base.file(relative)).asText.get()
    }
    val harmonyModules = requestedProjects ?: scriptsByProject.filterValues(::declaresHarmonyTarget).keys
    val projectAccessor = Regex("""\bprojects\.([a-zA-Z0-9_.]+)""")
    val literalProject = Regex("""\bproject\(\s*(?:path\s*=\s*)?"([^"]+)"\s*[,)]""")
    val segmentSeparator = Regex("[-_](.)")
    val pathsByAccessor = scriptsByProject.keys.associateBy { path ->
        path.removePrefix(":").split(':').joinToString(".") { segment ->
            segmentSeparator.replace(segment) { it.groupValues[1].uppercase() }
        }
    }

    // Every declared target needs real variants for its entire project dependency graph.
    val modules = harmonyModules.toMutableSet()
    val pending = ArrayDeque(harmonyModules)
    while (pending.isNotEmpty()) {
        val script = scriptsByProject.getValue(pending.removeFirst())
        val accessors = projectAccessor.findAll(scriptCommentsAndStrings.replace(script, ""))
            .mapNotNull { pathsByAccessor[it.groupValues[1].removeSuffix(".dependencyProject")] }
        val literals = literalProject.findAll(script).map { it.groupValues[1] }.filter { it in scriptsByProject }
        for (path in accessors + literals) {
            if (modules.add(path)) pending.addLast(path)
        }
    }

    val descriptors = modules.flatMap { path ->
        val segments = path.removePrefix(":").split(':')
        segments.indices.map { ":${segments.take(it + 1).joinToString(":")}" }
    }.distinct()
    val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
    for (path in descriptors) {
        include(path)
        val relative = path.removePrefix(":").replace(':', '/')
        project(path).apply {
            projectDir = if (path in modules) repository.resolve(relative)
            else {
                // Keep grouping descriptors outside regular source and content roots.
                workspace.resolve("project-paths/$relative").apply { mkdirs() }
            }
        }
    }
    return harmonyModules.toList()
}
