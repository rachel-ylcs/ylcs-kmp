package love.yinlin.gradle.task

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.DataOutputStream
import java.io.File
import java.util.Arrays
import java.util.TreeMap
import javax.inject.Inject

@CacheableTask
abstract class GenerateNativeResourcesTask : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val ownResources: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val dependencyResources: ConfigurableFileCollection
    @get:OutputDirectory abstract val mergedResources: DirectoryProperty
    @get:OutputDirectory abstract val nativeDirectory: DirectoryProperty
    @get:Inject protected abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun generate() {
        val ownFiles = ownResources.get().asFile.resourceFiles()
        val resources = TreeMap<String, File> { first, second ->
            Arrays.compareUnsigned(first.toByteArray(), second.toByteArray())
        }
        for (directory in dependencyResources.files) {
            for ((path, file) in directory.resourceFiles()) {
                if (path in ownFiles) continue
                val previous = resources.putIfAbsent(path, file)
                if (previous != null) throw GradleException("Duplicate Native resource '$path' in ${this.path}: $previous and $file")
            }
        }
        resources.putAll(ownFiles)
        writeNativeResources(fileSystem, mergedResources.get().asFile, resources)

        val native = nativeDirectory.get().asFile
        fileSystem.delete { delete(native) }
        native.mkdirs()
        writePack(native, resources)
        native.resolve("data.S").writeText(assembly)
    }

    // Count, fixed-size entries (path offset, size, data offset), then NUL-terminated UTF-8 paths.
    private fun writePack(native: File, resources: Map<String, File>) {
        DataOutputStream(native.resolve("index.bin").outputStream().buffered()).use { index ->
            index.writeInt(Integer.reverseBytes(resources.size))
            var pathOffset = Math.addExact(4, Math.multiplyExact(resources.size, 16))
            var dataOffset = 0L
            val paths = resources.keys.map { it.toByteArray() }
            native.resolve("resources.bin").outputStream().buffered().use { payload ->
                for ((path, file) in paths.zip(resources.values)) {
                    val size = file.length()
                    if (size > Int.MAX_VALUE) throw GradleException("Native resource '${file.name}' does not fit in a ByteArray")
                    index.writeInt(Integer.reverseBytes(pathOffset))
                    index.writeInt(Integer.reverseBytes(size.toInt()))
                    index.writeLong(java.lang.Long.reverseBytes(dataOffset))
                    file.inputStream().use { it.copyTo(payload) }
                    pathOffset = Math.addExact(pathOffset, path.size + 1)
                    dataOffset += size
                }
            }
            for (path in paths) {
                index.write(path)
                index.writeByte(0)
            }
        }
    }

    private fun File.resourceFiles(): Map<String, File> = walkTopDown().filter { it.isFile }
        .associateBy { it.relativeTo(this).invariantSeparatorsPath }

    private val assembly = """
        #if defined(__APPLE__)
        .section __TEXT,__const
        .subsections_via_symbols
        #define LABEL(name) _##name
        #elif defined(_WIN32)
        .section .rdata,"dr"
        #define LABEL(name) name
        #else
        .section .rodata,"a",%progbits
        .hidden rachel_resources_index
        .hidden rachel_resources_data
        #define LABEL(name) name
        #endif
        .globl LABEL(rachel_resources_index)
        LABEL(rachel_resources_index):
        .incbin "index.bin"
        .globl LABEL(rachel_resources_data)
        LABEL(rachel_resources_data):
        .incbin "resources.bin"
        .byte 0
        #if !defined(__APPLE__) && !defined(_WIN32)
        .section .note.GNU-stack,"",%progbits
        #endif
    """.trimIndent() + "\n"

}
