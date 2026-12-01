package love.yinlin.repository.openharmony

import love.yinlin.repository.nativecompose.SourceWorkspace
import love.yinlin.repository.nativecompose.sourceHash
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.nio.file.Files
import javax.inject.Inject

@DisableCachingByDefault(because = "The installed SDK is cached in vendor by release digest and host")
abstract class InstallHarmonySdk @Inject constructor(
    private val process: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val sdkSpec: RegularFileProperty
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val archive: RegularFileProperty
    @get:Internal abstract val destination: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:OutputFile val receipt get() = destination.file(".installed")

    private val components = listOf("native", "ets", "js", "toolchains")
    private val required get() = components.map { "$it/oh-uni-package.json" } +
        listOf("native/llvm/bin/clang$harmonyExe", "native/sysroot/usr/lib/aarch64-linux-ohos/libc.so")

    init {
        outputs.upToDateWhen { complete(destination.get().asFile) }
    }

    private fun complete(directory: File): Boolean = required.all { directory.resolve(it).isFile }

    @TaskAction
    fun install() {
        val sdk = destination.get().asFile
        val spec = sdkSpec.get().asFile.harmonyProperties()
        val sha256 = spec.getProperty("sha256")
        val root = sdk.parentFile
        SourceWorkspace(root).locked(root) {
            if (complete(sdk) && receipt.get().asFile.takeIf(File::isFile)?.readText()?.trim() == sha256) return@locked
            // Gradle creates the parent of the receipt before executing the task.
            if (sdk.list()?.isEmpty() == true) Files.delete(sdk.toPath())
            check(!sdk.exists()) { "Incomplete managed OpenHarmony SDK at $sdk" }
            val input = archive.orNull?.asFile?.also {
                check(it.sourceHash().equals(sha256, ignoreCase = true)) { "OpenHarmony SDK SHA-256 mismatch for $it" }
            } ?: run {
                check(!offlineMode.get()) { "OpenHarmony SDK is missing offline. Set -Pharmony.sdk.archive to the official archive." }
                logger.lifecycle("Downloading the OpenHarmony SDK for $harmonyHost x64")
                HarmonyDownloads().use { it.archive(spec.getProperty("url"), sha256, temporaryDir.resolve("sdk.tar.gz")) }
            }
            val stage = Files.createTempDirectory(root.toPath(), "extract-").toFile()
            try {
                val entries = process.harmonyCommand(listOf("tar", "-tzf", input.absolutePath), stage, capture = true).lines()
                val selected = components.map { component ->
                    val pattern = Regex("ohos-sdk/$harmonyHost/$component-$harmonyHost-[^/]+\\.zip")
                    checkNotNull(entries.singleOrNull { pattern.matches(it) }) { "Expected one $harmonyHost $component archive in $input" }
                }
                process.harmonyCommand(listOf("tar", "-xzf", input.absolutePath, "--") + selected, stage)
                val prepared = stage.resolve("sdk").apply { mkdir() }
                for (entry in selected) {
                    val zip = stage.resolve(entry)
                    val arguments = if (harmonyWindows) listOf("tar", "-xf", zip.absolutePath, "-C", prepared.absolutePath)
                    else listOf("unzip", "-q", zip.absolutePath, "-d", prepared.absolutePath)
                    process.harmonyCommand(arguments, stage)
                }
                check(complete(prepared)) { "The released OpenHarmony SDK archive is incomplete for $harmonyHost" }
                prepared.resolve(".installed").writeText("$sha256\n")
                Files.move(prepared.toPath(), sdk.toPath())
                if (!archive.isPresent) Files.deleteIfExists(input.toPath())
                logger.lifecycle("Installed the OpenHarmony SDK at $sdk")
            }
            finally {
                files.delete { delete(stage) }
            }
        }
    }
}
