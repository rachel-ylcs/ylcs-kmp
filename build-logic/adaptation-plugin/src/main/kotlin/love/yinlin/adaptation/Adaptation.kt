package love.yinlin.adaptation

import org.gradle.api.Plugin
import org.gradle.api.Project
import java.io.File

open class Adaptation {
    internal var coordinate: String? = null
        private set
    internal val platforms = mutableSetOf<String>()
    lateinit var directory: File
        internal set

    fun upstream(coordinate: String) {
        require(coordinate.split(':').let { it.size == 2 && it.all { segment -> segment.isNotBlank() } }) {
            "Expected an upstream group:artifact, got $coordinate"
        }
        this.coordinate = coordinate
    }

    fun native() { platforms.add("native") }
    fun harmony() { platforms.add("harmony") }

    internal var sourcesArtifact: String? = null
        private set
    internal val sourceFolders = mutableMapOf<String, List<String>>()

    fun sourcesArtifact(notation: String) { sourcesArtifact = notation }
    fun upstreamSources(sourceSet: String, vararg directories: String) {
        require(directories.all { path -> path.split('/').all { it.isNotBlank() && it != "." && it != ".." && ':' !in it && '\\' !in it } }) {
            "Expected paths inside the upstream sources archive: ${directories.joinToString()}"
        }
        sourceFolders[sourceSet] = directories.toList()
    }
}

class AdaptationPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val adaptation = project.extensions.create("adaptation", Adaptation::class.java)
        val settings = project.gradle.extensions.extraProperties
        val key = "rachel.adaptation.project.${project.path}"
        if (!settings.has(key)) return
        val registration = settings.get(key) as Map<*, *>
        val coordinate = registration["upstream"] as String
        val version = registration["version"] as String
        val targets = (registration["targets"] as List<*>).filterIsInstance<String>().toSet()
        val output = registration["output"] as File
        adaptation.directory = project.projectDir.canonicalFile
        adaptation.upstream(coordinate)
        if ("ohos_arm64" in targets) adaptation.harmony() else adaptation.native()
        project.configureSourceAdaptation(adaptation, coordinate, version, targets, output)
    }
}

fun Project.loadAdaptation(directory: File, coordinate: String, platform: String): File {
    pluginManager.apply(AdaptationPlugin::class.java)
    val adaptation = extensions.getByType(Adaptation::class.java)
    adaptation.directory = directory.canonicalFile
    extensions.extraProperties.set("love.yinlin.adaptation.directory", adaptation.directory)
    apply(mapOf("from" to directory.resolve("build.gradle.kts")))
    check(adaptation.coordinate == coordinate && platform in adaptation.platforms) {
        "Expected $coordinate for $platform in ${directory.resolve("build.gradle.kts")}"
    }
    return adaptation.directory
}
