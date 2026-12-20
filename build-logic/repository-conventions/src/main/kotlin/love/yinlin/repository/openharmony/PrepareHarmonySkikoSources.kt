package love.yinlin.repository.openharmony

import love.yinlin.repository.upstream.SourceArchive
import love.yinlin.repository.upstream.UpstreamSources
import love.yinlin.repository.upstream.sourceCommand
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import javax.inject.Inject

abstract class PrepareHarmonySkikoSources @Inject constructor(
    private val files: FileSystemOperations
) : DefaultTask() {
    @get:Internal abstract val repositoryDirectory: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:Input abstract val version: Property<String>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val patch: RegularFileProperty
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction
    fun prepare(): Unit = UpstreamSources.withInputs(repositoryDirectory.get().asFile, offlineMode.get()) { inputs ->
        val archive = inputs.skiko(version.get())
        val staging = temporaryDir.resolve("skiko")
        files.delete { delete(staging) }
        try {
            val selected = SourceArchive.extract(archive.file, staging, stripRoot = true) {
                it.takeIf { path -> path == "skiko/gradle.properties" || path == "LICENSE" ||
                    listOf("commonMain", "nativeMain", "nativeJsMain").any { set ->
                        path.startsWith("skiko/src/$set/") ||
                            path.startsWith("skiko/skiko-skottie/src/$set/") ||
                            path.startsWith("skiko/skiko-ganesh/src/$set/") ||
                            path.startsWith("skiko/skiko-platform/src/$set/")
                    } }
            }
            check("skiko/gradle.properties" in selected)
            sourceCommand(staging, listOf("git", "-c", "core.autocrlf=false", "apply", patch.get().asFile.absolutePath),
                environment = mapOf("GIT_CEILING_DIRECTORIES" to staging.parentFile.absolutePath))
            staging.resolve(".prepared").writeText("${archive.metadata.getValue("sha256")}\n")
            files.sync {
                from(staging)
                into(destination)
            }
        }
        finally {
            files.delete { delete(staging) }
        }
    }
}
