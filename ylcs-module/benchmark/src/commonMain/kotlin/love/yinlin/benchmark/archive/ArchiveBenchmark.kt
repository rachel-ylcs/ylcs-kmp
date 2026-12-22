package love.yinlin.benchmark.archive

import kotlinx.benchmark.*
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.*
import love.yinlin.foundation.archive.tar.Tar
import love.yinlin.foundation.archive.zip.Zip

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ArchiveBenchmark {
    @Param("Zip", "Tar")
    var formatName: String = "Zip"

    private var format: ArchiveFormat = Zip()
    private var archived: ByteArray = []
    private val content = ByteArray(32768) { (it / 29 % 71).toByte() }

    @Setup
    open fun prepare() {
        format = if (formatName == "Tar") Tar() else Zip()
        archived = createArchive()
    }

    @Benchmark
    open fun createArchive(): ByteArray {
        val output = Buffer()
        format.openWriter(output).use { writer ->
            repeat(64) { index ->
                writer.writeEntry(ArchiveEntry("items/$index", ArchiveEntry.Kind.FILE, content.size.toLong()),
                    Buffer().apply { write(content) })
            }
            writer.finish()
        }
        return output.readByteArray()
    }

    @Benchmark
    open fun listEntries(): Int =
        format.openReader(ByteArrayArchiveInput(archived)).use { it.entries.size }

    @Benchmark
    open fun readSelectedEntry(): ByteArray =
        format.openReader(ByteArrayArchiveInput(archived)).use {
            val index = it.entries.indexOfFirst { entry -> entry.path == "items/63" }
            it.openEntry(index).use { source -> source.readByteArray() }
        }
}
