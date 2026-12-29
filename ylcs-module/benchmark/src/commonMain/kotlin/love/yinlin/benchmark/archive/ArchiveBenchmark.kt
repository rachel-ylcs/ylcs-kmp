package love.yinlin.benchmark.archive

import kotlinx.benchmark.*
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlin.random.Random
import love.yinlin.foundation.archive.*
import love.yinlin.foundation.archive.tar.Tar
import love.yinlin.foundation.archive.zip.Zip

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ArchiveBenchmark {
    @Param("Zip", "Tar")
    var formatName: String = "Zip"

    @Param("Text", "Random")
    var payload: String = "Text"

    private var format: ArchiveFormat = Zip()
    private var archived: ByteArray = []
    private var content: ByteArray = []
    private lateinit var reader: ArchiveReader
    private var selectedIndex: Int = 0

    @Setup
    open fun prepare() {
        format = if (formatName == "Tar") Tar() else Zip()
        content = if (payload == "Random") Random(1952).nextBytes(32768)
        else ByteArray(32768) { (it / 29 % 71).toByte() }
        archived = createArchive()
        check(readSelectedEntry().contentEquals(content))
        reader = format.openReader(ByteArrayArchiveInput(archived))
        selectedIndex = reader.entries.indexOfFirst { it.path == "items/63" }
    }

    @TearDown
    open fun closeReader() {
        reader.close()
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
    open fun openSelectedEntry() {
        reader.openEntry(selectedIndex).close()
    }

    @Benchmark
    open fun readSelectedEntry(): ByteArray =
        format.openReader(ByteArrayArchiveInput(archived)).use {
            val index = it.entries.indexOfFirst { entry -> entry.path == "items/63" }
            it.openEntry(index).use { source -> source.readByteArray() }
        }
}
