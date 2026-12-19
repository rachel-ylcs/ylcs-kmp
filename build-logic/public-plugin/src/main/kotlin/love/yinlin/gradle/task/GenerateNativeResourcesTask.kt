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
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import javax.inject.Inject

@CacheableTask
abstract class GenerateNativeResourcesTask : DefaultTask() {
    private data class Resource(val file: File, val compress: Boolean)
    private data class Entry(val path: ByteArray, val size: Int, val offset: Long, val compressed: Boolean)

    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val ownResources: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val dependencyResources: ConfigurableFileCollection
    @get:OutputDirectory abstract val mergedResources: DirectoryProperty
    @get:OutputDirectory abstract val nativeDirectory: DirectoryProperty
    @get:Inject protected abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun generate() {
        val ownFiles = ownResources.get().asFile.resourceFiles()
        val resources = TreeMap<String, Resource> { first, second ->
            Arrays.compareUnsigned(first.toByteArray(), second.toByteArray())
        }
        for (directory in dependencyResources.files) {
            for ((path, resource) in directory.resourceFiles()) {
                if (path in ownFiles) continue
                val previous = resources.putIfAbsent(path, resource)
                if (previous != null) throw GradleException("Duplicate Native resource '$path' in ${this.path}: ${previous.file} and ${resource.file}")
            }
        }
        resources.putAll(ownFiles)
        writeNativeResources(fileSystem, mergedResources.get().asFile, resources.mapValues { it.value.file })

        val native = nativeDirectory.get().asFile
        fileSystem.delete { delete(native) }
        native.mkdirs()
        writePack(native, resources)
        native.resolve("data.S").writeText(assembly)
    }

    private fun writePack(native: File, resources: Map<String, Resource>) {
        var rawOffset = 0L
        var expandedOffset = 0L
        val entries = resources.map { (path, resource) ->
            val size = resource.file.length()
            if (size > Int.MAX_VALUE) throw GradleException("Native resource '$path' does not fit in a ByteArray")
            val compressed = resource.compress && size != 0L
            val offset = if (compressed) expandedOffset else rawOffset
            if (compressed) expandedOffset = Math.addExact(expandedOffset, size)
            else rawOffset = Math.addExact(rawOffset, size)
            Entry(path.toByteArray(), size.toInt(), offset, compressed)
        }
        if (expandedOffset > Int.MAX_VALUE) throw GradleException("Compressed Native resources exceed the unpacked size limit in $path")
        val files = resources.values.zip(entries)
        native.resolve("resources.bin").outputStream().buffered().use { payload ->
            for ((resource, entry) in files) {
                if (!entry.compressed) resource.file.inputStream().use { it.copyTo(payload) }
            }
        }
        val packed = native.resolve("compressed.bin")
        if (expandedOffset == 0L) packed.writeText("")
        else {
            val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
            try {
                DeflaterOutputStream(packed.outputStream().buffered(), deflater).use { payload ->
                    for ((resource, entry) in files) {
                        if (entry.compressed) resource.file.inputStream().use { it.copyTo(payload) }
                    }
                }
            }
            finally {
                deflater.end()
            }
        }

        // Count, packed and expanded sizes, then entries (path offset, size, data offset, compression flag).
        DataOutputStream(native.resolve("index.bin").outputStream().buffered()).use { index ->
            index.writeInt(Integer.reverseBytes(resources.size))
            index.writeInt(Integer.reverseBytes(Math.toIntExact(packed.length())))
            index.writeInt(Integer.reverseBytes(expandedOffset.toInt()))
            var pathOffset = Math.addExact(12, Math.multiplyExact(entries.size, 20))
            for (entry in entries) {
                index.writeInt(Integer.reverseBytes(pathOffset))
                index.writeInt(Integer.reverseBytes(entry.size))
                index.writeLong(java.lang.Long.reverseBytes(entry.offset))
                index.writeInt(Integer.reverseBytes(if (entry.compressed) 1 else 0))
                pathOffset = Math.addExact(pathOffset, entry.path.size + 1)
            }
            for (entry in entries) {
                index.write(entry.path)
                index.writeByte(0)
            }
        }
    }

    private fun File.resourceFiles(): Map<String, Resource> {
        val compress = resolve("compress.txt").readText().toBooleanStrict()
        val directory = resolve("files")
        return directory.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(directory).invariantSeparatorsPath to Resource(it, compress) }
    }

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
        .hidden rachel_resources_index_v2
        .hidden rachel_resources_data
        .hidden rachel_resources_compressed
        #define LABEL(name) name
        #endif
        .globl LABEL(rachel_resources_index_v2)
        LABEL(rachel_resources_index_v2):
        .incbin "index.bin"
        .globl LABEL(rachel_resources_data)
        LABEL(rachel_resources_data):
        .incbin "resources.bin"
        .byte 0
        .globl LABEL(rachel_resources_compressed)
        LABEL(rachel_resources_compressed):
        .incbin "compressed.bin"
        .byte 0
        #if !defined(__APPLE__) && !defined(_WIN32)
        .section .note.GNU-stack,"",%progbits
        #endif
    """.trimIndent() + "\n"

}
