package love.yinlin.repository.openharmony

import groovy.json.JsonSlurper
import love.yinlin.repository.upstream.SourceWorkspace
import love.yinlin.repository.upstream.sourceHash
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import javax.inject.Inject

internal fun Project.harmonyToolsSource(repository: File, field: String): Provider<String> {
    val variable = if (field == "url") "HARMONY_COMMAND_LINE_TOOLS_URL" else "HARMONY_COMMAND_LINE_TOOLS_SHA256"
    val local = layout.projectDirectory.file(repository.resolve("vendor/open-harmony/command-line-tools/downloads.properties").absolutePath)
    return providers.environmentVariable(variable).filter { it.isNotBlank() }.orElse(
        providers.fileContents(local).asText.map { text ->
            Properties().apply { load(text.reader()) }.getProperty("$harmonyHost.$field")
        },
    )
}

@DisableCachingByDefault(because = "The vendor installation is keyed by the verified archive digest")
abstract class InstallHarmonyCommandLineTools @Inject constructor(
    private val process: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:Internal abstract val destination: DirectoryProperty
    @get:Internal abstract val url: Property<String>
    @get:Internal abstract val digest: Property<String>
    @get:Internal abstract val archive: RegularFileProperty
    @get:Internal abstract val offline: Property<Boolean>
    @get:Internal abstract val api: Property<Int>
    @get:Internal abstract val packagingSdk: DirectoryProperty

    @TaskAction
    fun install() {
        val tools = installHarmonyCommandLineTools(destination.get().asFile, url.orNull, digest.orNull, archive.orNull?.asFile,
            offline.get(), api.get(), scanKit = true, process, files, packagingSdk.orNull?.asFile)
        logger.lifecycle("HarmonyOS Command Line Tools are available at $tools")
    }
}

internal fun hasHarmonyPackagingSdk(sdk: File, api: Int, scanKit: Boolean): Boolean {
    val manifest = sdk.resolve("default/sdk-pkg.json")
    if (!manifest.isFile || (scanKit && !sdk.resolve("default/hms/ets/kits/@kit.ScanKit.d.ts").isFile)) return false
    val metadata = JsonSlurper().parse(manifest) as? Map<*, *>
    return (metadata?.get("data") as? Map<*, *>)?.get("apiVersion")?.toString()?.toIntOrNull() == api
}

internal fun hasHarmonyCommandLineTools(root: File, api: Int, scanKit: Boolean, packagingSdk: File? = null): Boolean {
    val suffix = if (harmonyWindows) ".bat" else ""
    return root.resolve("bin/hvigorw$suffix").isFile && root.resolve("bin/ohpm$suffix").isFile &&
        hasHarmonyPackagingSdk(packagingSdk ?: root.resolve("sdk"), api, scanKit)
}

internal fun cachedHarmonyCommandLineTools(root: File, api: Int, scanKit: Boolean, packagingSdk: File? = null): File? =
    root.listFiles().orEmpty()
        .filter { it.isDirectory && it.name.matches(Regex("[0-9a-f]{64}")) }
        .sortedByDescending { it.lastModified() }
        .map { it.resolve("command-line-tools") }
        .firstOrNull { hasHarmonyCommandLineTools(it, api, scanKit, packagingSdk) }

internal fun installHarmonyCommandLineTools(
    root: File,
    url: String?,
    sha256: String?,
    localArchive: File?,
    offline: Boolean,
    api: Int,
    scanKit: Boolean,
    process: ExecOperations,
    files: FileSystemOperations,
    packagingSdk: File? = null,
): File {
    val digest = sha256?.trim()?.lowercase()
    if (digest.isNullOrEmpty()) cachedHarmonyCommandLineTools(root, api, scanKit, packagingSdk)?.let { return it }
    check(digest != null && digest.matches(Regex("[0-9a-f]{64}"))) {
        "Configure the official DevEco Command Line Tools ZIP and its SHA-256 using HARMONY_COMMAND_LINE_TOOLS_URL and HARMONY_COMMAND_LINE_TOOLS_SHA256, or set harmony.commandLineTools to an installed directory."
    }
    val versionRoot = root.resolve(digest).apply { mkdirs() }
    val installation = versionRoot.resolve("command-line-tools")
    return SourceWorkspace(versionRoot).locked(versionRoot) {
        if (hasHarmonyCommandLineTools(installation, api, scanKit, packagingSdk)) return@locked installation
        check(!installation.exists()) { "The cached Command Line Tools directory is incomplete at $installation" }
        val staging = Files.createTempDirectory(versionRoot.toPath(), "install-").toFile()
        try {
            val input = localArchive?.also {
                check(it.isFile && it.sourceHash().equals(digest, ignoreCase = true)) { "Invalid DevEco Command Line Tools archive or SHA-256" }
            } ?: run {
                check(!offline) { "DevEco Command Line Tools is missing in offline mode" }
                val urls = url?.trim()?.split(Regex("\\s+")).orEmpty()
                check(urls.isNotEmpty() && urls.all { URI(it).scheme == "https" && URI(it).host != null }) {
                    "Expected an HTTPS ZIP URL or ordered HTTPS part URLs for the DevEco Command Line Tools"
                }
                HarmonyDownloads().use { it.archive(urls, digest, staging.resolve("tools.zip")) }
            }
            val unpacked = staging.resolve("extracted").apply { mkdirs() }
            val args = if (harmonyWindows) listOf("tar", "--exclude", "*/emulator/*", "--exclude", "emulator/*", "-xf", input.absolutePath, "-C", unpacked.absolutePath)
            else listOf("unzip", "-q", input.absolutePath, "-x", "*/emulator/*", "emulator/*", "-d", unpacked.absolutePath)
            process.harmonyCommand(args, staging)
            val prepared = sequenceOf(unpacked.resolve("command-line-tools"), unpacked)
                .firstOrNull { hasHarmonyCommandLineTools(it, api, scanKit, packagingSdk) }
            checkNotNull(prepared) { "The archive must contain the host DevEco Command Line Tools. Supply a complete HarmonyOS SDK API $api with the required kits via DEVECO_SDK_HOME if it is separate from the archive." }
            if (!harmonyWindows) {
                val executables = listOf("bin/hvigorw", "bin/ohpm")
                for (path in executables) check(prepared.resolve(path).setExecutable(true)) { "Cannot enable execution for $path" }
            }
            Files.move(prepared.toPath(), installation.toPath(), StandardCopyOption.ATOMIC_MOVE)
            installation
        }
        finally {
            files.delete { delete(staging) }
        }
    }
}
