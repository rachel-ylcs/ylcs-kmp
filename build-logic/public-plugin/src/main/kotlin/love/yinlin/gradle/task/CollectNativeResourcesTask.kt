package love.yinlin.gradle.task

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.FileTree
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import javax.inject.Inject

data class NativeResourceSource(
    @get:Input val name: String,
    @get:Input val ancestors: Set<String>,
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) val files: FileTree,
)

@CacheableTask
abstract class CollectNativeResourcesTask : DefaultTask() {
    @get:Input abstract val compress: Property<Boolean>
    @get:Nested abstract val resourceSources: ListProperty<NativeResourceSource>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
    @get:Inject protected abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun collect() {
        val candidates = sortedMapOf<String, MutableList<Pair<NativeResourceSource, File>>>()
        for (source in resourceSources.get()) {
            source.files.visit {
                if (!isDirectory) candidates.getOrPut(relativePath.pathString) { mutableListOf() }.add(source to file)
            }
        }
        val resources = candidates.mapValues { (path, entries) ->
            val overridden = entries.flatMap { (source, _) -> source.ancestors }.toSet()
            val winners = entries.filter { (source, _) -> source.name !in overridden }
            if (winners.size != 1) {
                val sources = winners.joinToString { (source, _) -> "src/${source.name}/resources" }
                throw GradleException("Native resource '$path' is defined by overlapping source sets in ${this.path}: $sources")
            }
            winners.single().second
        }
        val directory = outputDirectory.get().asFile
        fileSystem.delete { delete(directory) }
        writeNativeResources(fileSystem, directory.resolve("files"), resources)
        directory.resolve("compress.txt").writeText(compress.get().toString())
    }
}

internal fun writeNativeResources(fileSystem: FileSystemOperations, directory: File, resources: Map<String, File>) {
    val paths = mutableMapOf<String, String>()
    for (path in resources.keys) {
        val parts = path.split('/')
        for (count in 1..parts.size) {
            val prefix = parts.take(count).joinToString("/")
            val existing = paths.putIfAbsent(prefix.lowercase(), prefix)
            if (existing != null && existing != prefix) throw GradleException("Native resource paths differ only by case: '$existing' and '$prefix'")
            if (count < parts.size && prefix in resources) throw GradleException("Native resource '$prefix' is both a file and a directory")
        }
    }
    fileSystem.delete { delete(directory) }
    directory.mkdirs()
    for ((path, file) in resources) {
        val destination = directory.resolve(path)
        destination.parentFile.mkdirs()
        file.copyTo(destination)
    }
}
