package love.yinlin.gradle.task

import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.process.ExecOperations
import java.util.Properties
import javax.inject.Inject

internal abstract class AppendNativeResourceObjects : Action<Task> {
    abstract val outputArchive: RegularFileProperty
    abstract val objectsDirectory: DirectoryProperty
    abstract val konanProperties: RegularFileProperty
    abstract val konanDataDirectory: DirectoryProperty
    abstract val konanHost: Property<String>
    @get:Inject protected abstract val execOperations: ExecOperations

    override fun execute(task: Task) {
        val properties = Properties().apply { konanProperties.get().asFile.inputStream().use(::load) }
        val ar = nativeResourceLlvmTool(properties, konanDataDirectory.get().asFile, konanHost.get(), "llvm-ar")
        val objects = objectsDirectory.get().asFile
        execOperations.exec {
            commandLine(ar.path, "rcsD", outputArchive.get().asFile.canonicalPath,
                objects.resolve("rachel_resources_data.o").path)
        }
    }
}
