package love.yinlin.adaptation

import org.gradle.api.DefaultTask
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import javax.inject.Inject

@CacheableTask
abstract class PrepareAdaptationSources @Inject constructor(
    private val archives: ArchiveOperations,
    private val files: FileSystemOperations,
    private val exec: ExecOperations,
) : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE)
    abstract val upstream: ConfigurableFileCollection
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val patches: ConfigurableFileCollection
    @get:Input abstract val upstreamModule: Property<String>
    @get:Input abstract val upstreamVersion: Property<String>
    @get:Input abstract val patchOrder: ListProperty<String>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
    @get:OutputFile abstract val provenance: RegularFileProperty

    @TaskAction
    fun prepare() {
        val output = outputDirectory.get().asFile
        val source = upstream.singleFile
        files.sync {
            from(archives.zipTree(source))
            into(output)
        }
        val ordered = patches.files.sortedWith(compareBy({ patchOrder.get().indexOf(it.parentFile.name) }, { it.name }))
        if (ordered.isNotEmpty()) {
            val gitDirectory = temporaryDir.resolve("patch-index")
            exec.exec { commandLine("git", "init", "-q", "--bare", gitDirectory.absolutePath) }
            for (patch in ordered) {
                val arguments = listOf("git", "--git-dir=${gitDirectory.absolutePath}", "--work-tree=${output.absolutePath}", "apply", "--whitespace=nowarn")
                for (opts in listOf(listOf("--check"), emptyList())) {
                    exec.exec {
                        workingDir(output)
                        commandLine(arguments + opts + patch.absolutePath)
                    }
                }
            }
        }
        val manifest = provenance.get().asFile
        manifest.parentFile.mkdirs()
        manifest.writeText(buildString {
            appendLine("upstream=${upstreamModule.get()}:${upstreamVersion.get()}")
            appendLine("sources.sha256=${source.sha256()}")
            for ((index, patch) in ordered.withIndex()) {
                appendLine("patch.${index + 1}=${patch.parentFile.name}/${patch.name}")
                appendLine("patch.${index + 1}.sha256=${patch.sha256()}")
            }
        })
    }

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().buffered().use { input ->
            DigestInputStream(input, digest).use { it.transferTo(OutputStream.nullOutputStream()) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
