package love.yinlin.adaptation

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.provider.Provider
import java.io.File

private const val ScriptDefinition = "rachel.adaptation.scriptDefinition"

open class Adaptation {
    internal var coordinate: String? = null
        private set
    internal var declaredVersion: String? = null
    internal val platforms = mutableSetOf<String>()
    lateinit var directory: File
        internal set

    fun upstream(coordinate: String) {
        require(coordinate.split(':').let { it.size == 2 && it.all { segment -> segment.isNotBlank() } }) {
            "Expected an upstream group:artifact, got $coordinate"
        }
        this.coordinate = coordinate
    }

    fun upstream(dependency: Provider<MinimalExternalModuleDependency>) = upstream(dependency.get())

    @JvmName("upstreamCatalogVersion")
    fun upstream(version: Provider<String>) { declaredVersion = version.get() }

    fun upstream(dependency: MinimalExternalModuleDependency) {
        upstream("${dependency.module.group}:${dependency.module.name}")
        val version = dependency.versionConstraint
        declaredVersion = version.strictVersion.ifEmpty { version.requiredVersion }.ifEmpty { version.preferredVersion }.ifEmpty { null }
    }

    fun native() { platforms.add("native") }
    fun harmony() { platforms.add("harmony") }

    internal var sourcesArtifact: String? = null
        private set
    internal val sourceFolders = mutableMapOf<String, List<String>>()
    internal val optIns = linkedSetOf<String>()

    fun sourcesArtifact(notation: String) { sourcesArtifact = notation }
    fun optIn(vararg annotations: String) { optIns += annotations }
    fun upstreamSources(sourceSet: String, vararg directories: String) {
        require(directories.all { path -> path.split('/').all { it.isNotBlank() && it != "." && it != ".." && ':' !in it && '\\' !in it } }) {
            "Expected paths inside the upstream sources archive: ${directories.joinToString()}"
        }
        sourceFolders[sourceSet] = directories.toList()
    }
}

fun Project.adaptation(configure: Adaptation.() -> Unit) {
    val extension = extensions.findByType(Adaptation::class.java)
    if (extension != null) extension.configure()
    else {
        check(extensions.extraProperties.has("rachel.adaptation.scriptClasspath")) { "Apply love.yinlin.adaptation before configuring adaptation" }
        val declaration = Adaptation().apply(configure)
        extensions.extraProperties.set(ScriptDefinition, mapOf(
            "coordinate" to declaration.coordinate, "version" to declaration.declaredVersion, "platforms" to declaration.platforms.toList(),
            "sourcesArtifact" to declaration.sourcesArtifact, "sourceFolders" to declaration.sourceFolders.toMap(),
            "optIns" to declaration.optIns.toList(),
        ))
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
    adaptation.upstream(coordinate)
    if (platform == "harmony") adaptation.harmony() else adaptation.native()
    configureAdaptationScript(directory.resolve("build.gradle.kts"))
    check(adaptation.coordinate == coordinate && platform in adaptation.platforms) {
        "Expected $coordinate for $platform in ${directory.resolve("build.gradle.kts")}"
    }
    return adaptation.directory
}

fun Project.configureAdaptationScript(script: File) {
    if (!script.isFile) return
    val adaptation = extensions.getByType(Adaptation::class.java)
    val source = providers.fileContents(layout.file(providers.provider { script }).get()).asText.get()
    val content = source.lines().partition { it.trimStart().startsWith("import ") }
    val classpath = File(Adaptation::class.java.protectionDomain.codeSource.location.toURI())
    val shared = extensions.extraProperties
    shared.set("rachel.adaptation.scriptClasspath", classpath)
    val generated = layout.buildDirectory.file("adaptation/configuration.gradle.kts").get().asFile
    val text = content.first.joinToString("\n", postfix = "\n\n") +
        "buildscript { dependencies { classpath(files(project.extensions.extraProperties.get(\"rachel.adaptation.scriptClasspath\"))) } }\n" +
        "val libs by lazy { project.extensions.getByType(org.gradle.api.artifacts.VersionCatalogsExtension::class.java).named(\"libs\") }\n" +
        content.second.joinToString("\n")
    if (!generated.isFile || generated.readText() != text) {
        generated.parentFile.mkdirs()
        generated.writeText(text)
    }
    apply(mapOf("from" to generated))
    if (shared.has(ScriptDefinition)) {
        val declaration = shared.get(ScriptDefinition) as Map<*, *>
        (declaration["coordinate"] as? String)?.let(adaptation::upstream)
        adaptation.declaredVersion = declaration["version"] as? String
        adaptation.platforms.addAll((declaration["platforms"] as Iterable<*>).filterIsInstance<String>())
        (declaration["sourcesArtifact"] as? String)?.let(adaptation::sourcesArtifact)
        adaptation.optIns.addAll((declaration["optIns"] as Iterable<*>).filterIsInstance<String>())
        for ((name, sourceRoots) in declaration["sourceFolders"] as Map<*, *>) {
            adaptation.upstreamSources(name as String, *(sourceRoots as List<*>).filterIsInstance<String>().toTypedArray())
        }
    }
}
