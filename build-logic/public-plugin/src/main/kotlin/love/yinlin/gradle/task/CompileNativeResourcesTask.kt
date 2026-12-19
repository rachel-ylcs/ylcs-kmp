package love.yinlin.gradle.task

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.util.Properties
import javax.inject.Inject

@DisableCachingByDefault(because = "Uses the locally installed Kotlin/Native LLVM tools")
abstract class CompileNativeResourcesTask : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val inputsDirectory: DirectoryProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val konanProperties: RegularFileProperty
    @get:Internal abstract val konanDataDirectory: DirectoryProperty
    @get:Input abstract val konanHost: Property<String>
    @get:Input abstract val konanTarget: Property<String>
    @get:OutputFile abstract val archiveFile: RegularFileProperty
    @get:OutputDirectory abstract val objectDirectory: DirectoryProperty
    @get:Inject protected abstract val execOperations: ExecOperations

    @TaskAction
    fun compile() {
        val properties = Properties().apply { konanProperties.get().asFile.inputStream().use(::load) }
        val host = konanHost.get()
        val triple = requireNotNull(properties.getProperty("targetTriple.${konanTarget.get()}")) { "Missing Kotlin/Native target triple for ${konanTarget.get()}" }
        val clang = nativeResourceLlvmTool(properties, konanDataDirectory.get().asFile, host, "clang")
        val ar = nativeResourceLlvmTool(properties, konanDataDirectory.get().asFile, host, "llvm-ar")

        val inputs = inputsDirectory.get().asFile
        val archive = archiveFile.get().asFile
        archive.parentFile.mkdirs()
        val objects = objectDirectory.get().asFile.apply { mkdirs() }
        val objectFile = objects.resolve("rachel_resources_data.o")
        run(inputs, clang.path, "--target=$triple", "-c", "data.S", "-o", objectFile.path)
        if (archive.isFile) check(archive.delete()) { "Could not replace Native resource archive $archive" }
        run(inputs, ar.path, "rcsD", archive.path, objectFile.path)
    }

    private fun run(directory: File, vararg arguments: String) {
        execOperations.exec {
            workingDir(directory)
            commandLine(*arguments)
        }
    }
}

internal fun nativeResourceLlvmTool(properties: Properties, konanData: File, host: String, tool: String): File {
    val llvm = requireNotNull(properties.getProperty("llvm.$host.user")) { "Missing Kotlin/Native LLVM for $host" }
    val suffix = if (host == "mingw_x64") ".exe" else ""
    return konanData.resolve("dependencies/$llvm/bin/$tool$suffix").also {
        check(it.isFile) { "Kotlin/Native tool is missing: $it" }
    }
}
