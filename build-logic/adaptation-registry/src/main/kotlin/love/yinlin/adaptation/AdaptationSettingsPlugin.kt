package love.yinlin.adaptation

import org.gradle.api.Plugin
import org.gradle.api.IsolatedAction
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.initialization.Settings
import org.gradle.api.invocation.Gradle
import org.tomlj.Toml
import org.tomlj.TomlTable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties

private const val Routes = "rachel.adaptation.localRoutes"

fun adaptationProjectPath(coordinate: String): String {
    val name = coordinate.replace(Regex("[^a-zA-Z0-9]+"), "-").trim('-')
    val hash = MessageDigest.getInstance("SHA-256").digest(coordinate.toByteArray(Charsets.UTF_8))
        .take(5).joinToString("") { "%02x".format(it) }
    return ":adaptation-$name-$hash"
}

@Suppress("UnstableApiUsage")
class AdaptationSettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        settings.extensions.add("adaptations", AdaptationModules(settings))
        settings.gradle.lifecycle.beforeProject(AdaptationToolchain())
    }
}

@Suppress("UnstableApiUsage")
private class AdaptationToolchain : IsolatedAction<Project> {
    override fun execute(target: Project) {
        val shared = target.gradle.extensions.extraProperties
        val key = "rachel.adaptation.project.${target.path}"
        if (!shared.has(key)) return
        val registration = shared.get(key) as Map<*, *>
        if ("ohos_arm64" !in (registration["targets"] as List<*>)) return
        val workspace = shared.get("rachel.harmony.workspace") as File
        target.extensions.extraProperties.set("kotlin.native.home", workspace.resolve("dist").absolutePath)
    }
}

class AdaptationModules(private val settings: Settings) {
    private val supplied = mutableSetOf<String>()
    private var outputRoot = settings.settingsDir.resolve("vendor/adaptations")
    private val localProperties by lazy {
        Properties().apply {
            val path = settings.settingsDir.resolve("local.properties")
            if (path.isFile) path.inputStream().use(::load)
        }
    }

    fun directory(directory: String, catalog: String? = null) {
        val root = settings.settingsDir.resolve(directory).canonicalFile
        require(root.isDirectory) { "Missing adaptation directory: $root" }
        val input = catalog?.let { settings.settingsDir.resolve(it) } ?: defaultCatalog()
        val data = Toml.parse(input.toPath())
        check(!data.hasErrors()) { "Invalid adaptation version catalog $input: ${data.errors()}" }
        val libraries = data.getTableOrEmpty("libraries")
        val versions = data.getTableOrEmpty("versions")
        val coordinates = libraries.keySet().mapNotNull { alias -> catalogModule(libraries.get(listOf(alias)), versions) }
            .groupBy { (upstream, _) -> upstream.replace(':', '.') }
        for (folder in root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith('.') && !it.listFiles().isNullOrEmpty() }.sortedBy(File::getName)) {
            val coordinate = "${folder.name.substringBeforeLast('.')}:${folder.name.substringAfterLast('.')}"
            validateDirectory(folder, coordinate)
            if (coordinate in supplied) continue
            val targets = activeTargets(sourceTargets(folder))
            if (targets.isEmpty()) continue
            val candidate = coordinates[folder.name].orEmpty().distinct().singleOrNull()
                ?: error("Declare one pinned library coordinate for ${folder.name} in $input")
            module(folder.absolutePath, candidate.first, candidate.second, *targets.toTypedArray())
        }
    }

    fun module(directory: String, upstream: String, version: String, vararg targets: String) {
        val selected = activeTargets(targets.toList())
        if (selected.isEmpty()) return
        val root = settings.settingsDir.resolve(directory).canonicalFile
        validateDirectory(root, upstream)
        val path = adaptationProjectPath(upstream)
        settings.include(path)
        settings.project(path).apply {
            projectDir = root
            val script = root.resolve("build.gradle.kts")
            if (!script.isFile || !Regex("(?m)^\\s*plugins\\s*\\{").containsMatchIn(script.readText())) {
                buildFileName = defaultBuildScript(selected).relativeTo(root).path
            }
        }
        settings.gradle.extensions.extraProperties.set("rachel.adaptation.project.$path", mapOf("upstream" to upstream, "version" to version,
            "targets" to selected, "output" to outputRoot.resolve(path.removePrefix(":")).canonicalFile))
        settings.gradle.extensions.extraProperties.set("rachel.adaptation.path.$upstream", path)
        project(upstream, version, path, *selected.toTypedArray())
    }

    private fun activeTargets(targets: List<String>): List<String> {
        val extra = settings.gradle.extensions.extraProperties
        val harmony = extra.has("rachel.harmony.konanData") || extra.properties["rachel.harmony.isolated"] == true
        val nativeFlag = settings.providers.gradleProperty("rachel.native.compose").orNull ?: localProperties.getProperty("rachel.native.compose")
        return targets.filter { target ->
            if (target == "ohos_arm64") harmony && extra.get("rachel.harmony.enabled") == true
            else !harmony && !nativeFlag?.trim().equals("false", ignoreCase = true)
        }
    }

    private fun defaultCatalog(): File = listOf("libs.versions.toml", "gradle/libs.versions.toml")
        .map { settings.settingsDir.resolve(it) }.firstOrNull(File::isFile) ?: error("No version catalog for adaptations")

    private fun catalogModule(entry: Any?, versions: TomlTable): Pair<String, String>? {
        if (entry is String) {
            val parts = entry.split(':')
            return if (parts.size == 3) "${parts[0]}:${parts[1]}" to parts[2] else null
        }
        if (entry !is TomlTable) return null
        val coordinate = entry.getString("module") ?: "${entry.getString("group") ?: return null}:${entry.getString("name") ?: return null}"
        val value = entry.get("version")
        val pinned = when (value) {
            is String -> value
            is TomlTable -> value.getString("ref")?.let { versions.get(listOf(it)) }
                ?: value.getString("strictly") ?: value.getString("require")
            else -> null
        }
        return when (pinned) {
            is String -> coordinate to pinned
            is TomlTable -> (pinned.getString("strictly") ?: pinned.getString("require"))?.let { coordinate to it }
            else -> null
        }
    }

    private fun sourceTargets(folder: File): List<String> {
        val desktop = mapOf("windowsMain" to "mingw_x64", "linuxMain" to "linux_x64", "macosMain" to "macos_arm64")
        val declaration = folder.resolve("build.gradle.kts").takeIf(File::isFile)?.readText().orEmpty()
        val declaresHarmony = Regex("""(?m)^\s*harmony\(\)\s*$""").containsMatchIn(declaration)
        if (folder.resolve("src/adaptationMain").isDirectory) return desktop.values.toList() + "ohos_arm64"
        val leaves = desktop.filterKeys { folder.resolve("src/$it").isDirectory }.values.toList()
        val native = when {
            folder.resolve("src/nativeDesktopMain").isDirectory -> desktop.values.toList()
            leaves.isNotEmpty() -> leaves
            folder.resolve("patch/native").isDirectory -> desktop.values.toList()
            else -> emptyList()
        }
        val harmony = if (declaresHarmony || folder.resolve("src/harmonyMain").isDirectory || folder.resolve("patch/harmony").isDirectory) listOf("ohos_arm64") else emptyList()
        if (native.isNotEmpty() || harmony.isNotEmpty()) return native + harmony
        return if (folder.resolve("src/nativeMain").isDirectory || folder.resolve("patch/common").isDirectory) {
            desktop.values.toList() + "ohos_arm64"
        }
        else emptyList()
    }

    fun supplied(upstream: String) { supplied.add(upstream) }

    fun generatedDirectory(path: String) { outputRoot = settings.settingsDir.resolve(path).canonicalFile }

    private fun defaultBuildScript(targets: List<String>): File {
        val script = outputRoot.resolve("project.gradle.kts").canonicalFile
        val bridge = if ("ohos_arm64" in targets) "harmony-bridge" else "native-bridge"
        val contents = """
            import love.yinlin.adaptation.configureAdaptationScript

            plugins {
                id("love.yinlin.$bridge") apply false
                id("love.yinlin.adaptation")
                id("org.jetbrains.kotlin.multiplatform")
            }

            configureAdaptationScript(projectDir.resolve("build.gradle.kts"))
        """.trimIndent() + '\n'
        if (script.isFile && script.readText() == contents) return script
        script.parentFile.mkdirs()
        val staging = Files.createTempFile(script.parentFile.toPath(), ".adaptation-", ".gradle.kts")
        try {
            Files.writeString(staging, contents)
            Files.move(staging, script.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(staging)
        }
        return script
    }

    fun project(upstream: String, version: String, path: String, vararg targets: String) {
        require(path.startsWith(':')) { "Expected a Gradle project path for $upstream: $path" }
        supplied(upstream)
        register(upstream, version, targets.toSet(), path)
    }

    fun includeBuild(directory: File, name: String, modules: List<IncludedAdaptation>, registered: (IncludedAdaptation, ComponentSelector) -> Unit = { _, _ -> }) {
        modules.forEach { supplied(it.upstream) }
        settings.includeBuild(directory) {
            this.name = name
            dependencySubstitution {
                val substitution = this
                for (module in modules) {
                    val selector = substitution.project(module.projectPath)
                    register(module.upstream, module.version, module.targets, selector)
                    module.publication?.let { substitute(substitution.module(it)).using(selector) }
                    registered(module, selector)
                }
            }
        }
    }

    private fun register(upstream: String, version: String, targets: Set<String>, replacement: Any) {
        val coordinate = upstream.split(':')
        require(coordinate.size == 2 && coordinate.all { it.matches(Regex("[a-zA-Z0-9_.-]+")) }) { "Expected an upstream group:artifact, got $upstream" }
        require(version.isNotBlank() && targets.isNotEmpty()) { "Declare the pinned upstream version and targets for $upstream" }
        val extra = settings.gradle.extensions.extraProperties
        @Suppress("UNCHECKED_CAST")
        val existing = if (extra.has(Routes)) extra.get(Routes) as Map<String, List<Map<String, Any>>> else emptyMap()
        val routes = existing[upstream].orEmpty()
        check(routes.none { (it["targets"] as Set<*>).any(targets::contains) }) { "Overlapping local adaptations for $upstream and $targets" }
        extra.set(Routes, existing + (upstream to (routes + mapOf("version" to version, "targets" to targets, "replacement" to replacement))))
    }

    private fun validateDirectory(directory: File, upstream: String) {
        require(directory.isDirectory && directory.name == upstream.replace(':', '.')) {
            "Expected an adaptation directory named <group>.<artifact> for $upstream: $directory"
        }
    }
}

data class IncludedAdaptation(val upstream: String, val version: String, val projectPath: String, val targets: Set<String>, val publication: String? = null)

class LocalAdaptation internal constructor(val version: String, private val replacement: Any) {
    val projectPath: String? get() = replacement as? String
    fun selector(project: (String) -> ComponentSelector): ComponentSelector = if (replacement is String) project(replacement) else replacement as ComponentSelector
    fun matches(id: ComponentIdentifier): Boolean =
        if (replacement is String) id is ProjectComponentIdentifier && id.projectPath == replacement
        else (replacement as ComponentSelector).matchesStrictly(id)
}

fun Gradle.localAdaptation(coordinate: String, targets: Set<String>): LocalAdaptation? {
    if (targets.isEmpty()) return null
    var build: Gradle? = this
    while (build != null) {
        val extra = build.extensions.extraProperties
        @Suppress("UNCHECKED_CAST")
        val modules = if (extra.has(Routes)) extra.get(Routes) as Map<String, List<Map<String, Any>>> else emptyMap()
        val route = modules[coordinate].orEmpty().singleOrNull { (it["targets"] as Set<*>).containsAll(targets) }
        if (route != null) return LocalAdaptation(route["version"] as String, route.getValue("replacement"))
        build = build.parent
    }
    return null
}
