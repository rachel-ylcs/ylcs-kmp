package love.yinlin.adaptation

import org.gradle.api.initialization.Settings
import java.io.File

private val harmonyOptIn = Regex("(?m)^\\s*harmonyTarget\\s*=\\s*true\\s*(?://[^\\r\\n]*)?$")
private val scriptCommentsAndStrings = Regex("/\\*[\\s\\S]*?\\*/|\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\r\\n])*\"|//[^\\r\\n]*")

fun declaresHarmonyTarget(source: String): Boolean = harmonyOptIn.containsMatchIn(scriptCommentsAndStrings.replace(source, ""))

fun Settings.includeHarmonyProjects(repository: File): List<String> {
    val base = layout.settingsDirectory.dir(repository.relativeTo(settingsDir).path)
    val scripts = base.asFileTree.matching {
        include("ylcs-module/**/build.gradle.kts", "ylcs-app/**/build.gradle.kts")
        exclude("**/build/**", "**/.*/*", "**/src/**", "**/hap/**", "**/outputs/**", "**/work/**")
    }
    val scriptsByProject = scripts.files.sortedBy(File::getPath).associate { script ->
        val relative = script.relativeTo(repository).invariantSeparatorsPath
        ":${relative.substringBeforeLast('/').replace('/', ':')}" to relative
    }
    val enabled = scriptsByProject.mapNotNull { (path, relative) ->
        val source = providers.fileContents(base.file(relative)).asText.get()
        if (declaresHarmonyTarget(source)) path to source else null
    }.toMap()
    val modules = enabled.keys
    val enabledScripts = enabled.values.joinToString("\n")
    val projectsAccessor = Regex("""\bprojects\.([a-zA-Z0-9_.]+)""").findAll(enabledScripts).map { it.groupValues[1] }.toSet()
    val literalPaths = Regex("""\bproject\(\s*"([^"]+)"\s*\)""").findAll(enabledScripts).map { it.groupValues[1] }.toSet()
    val segmentSeparator = Regex("[-_](.)")
    val referenced = scriptsByProject.keys.filter { path ->
        val accessor = path.removePrefix(":").split(':').joinToString(".") { segment ->
            segmentSeparator.replace(segment) { it.groupValues[1].uppercase() }
        }
        path in literalPaths || projectsAccessor.any { it == accessor || it.startsWith("$accessor.") }
    }
    val descriptors = (modules + referenced).flatMap { path ->
        val segments = path.removePrefix(":").split(':')
        segments.indices.map { ":${segments.take(it + 1).joinToString(":")}" }
    }.distinct()
    val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
    for (path in descriptors) {
        include(path)
        val relative = path.removePrefix(":").replace(':', '/')
        project(path).apply {
            if (path in modules) projectDir = repository.resolve(relative)
            else {
                // Gradle still needs descriptors for accessors in platform blocks that are
                // not compiled for OHOS. Do not attach their regular IDEA content roots.
                projectDir = workspace.resolve("project-paths/$relative").apply { mkdirs() }
            }
        }
    }
    return modules.toList()
}
