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

abstract class PrepareHarmonyComposeMavenSources @Inject constructor(
    private val files: FileSystemOperations
) : DefaultTask() {
    @get:Internal abstract val repositoryDirectory: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:Input abstract val upstreamGroup: Property<String>
    @get:Input abstract val module: Property<String>
    @get:Input abstract val version: Property<String>
    @get:InputFile @get:Optional @get:PathSensitive(PathSensitivity.NONE) abstract val patch: RegularFileProperty
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction
    fun prepare(): Unit = UpstreamSources.withInputs(repositoryDirectory.get().asFile, offlineMode.get()) { inputs ->
        val group = upstreamGroup.get()
        val name = module.get()
        val archive = inputs.composeMaven(group, name, version.get())
        val license = "META-INF/${group.replace('.', '/')}/$name/LICENSE.txt"
        val staging = temporaryDir.resolve("sources")
        files.delete { delete(staging) }
        try {
            SourceArchive.extract(archive.file, staging, stripRoot = false) { path ->
                val sourceSet = path.substringBefore('/')
                when {
                    path == license -> "LICENSE.txt"
                    name == "material3" && path == "nonJvmMain/androidx/compose/material3/CalendarLocale.nonJvm.kt" -> null
                    sourceSet.endsWith("Main") && path.endsWith(".kt") -> "src/$sourceSet/kotlin/${path.substringAfter('/')}"
                    else -> null
                }
            }
            check(staging.resolve("LICENSE.txt").isFile && staging.resolve("src/commonMain/kotlin").isDirectory) {
                "Missing published sources or license for $group:$name:${version.get()}"
            }
            patch.orNull?.asFile?.let {
                sourceCommand(staging, listOf("git", "-c", "core.autocrlf=false", "apply", it.absolutePath),
                    environment = mapOf("GIT_CEILING_DIRECTORIES" to staging.parentFile.absolutePath))
            }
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
