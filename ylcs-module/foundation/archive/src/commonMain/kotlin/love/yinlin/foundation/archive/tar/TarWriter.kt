package love.yinlin.foundation.archive.tar

import kotlinx.io.EOFException
import kotlinx.io.Sink
import kotlinx.io.Source
import love.yinlin.foundation.archive.*

internal class TarWriter(private val output: Sink) : ArchiveWriter {
    private val header = ByteArray(TAR_BLOCK_SIZE)
    private var closed = false

    override fun writeEntry(entry: ArchiveEntry, content: Source) {
        requireEntry(entry, ArchiveEntry.Kind.FILE)
        write(entry, content)
    }

    override fun writeDirectory(entry: ArchiveEntry) {
        requireEntry(entry, ArchiveEntry.Kind.DIRECTORY)
        write(entry, null)
    }

    private fun write(entry: ArchiveEntry, content: Source?) {
        check(!closed) { "TAR writer is closed" }
        try {
            TarHeaders.writeEntryHeader(output, entry, header)
            if (content != null) {
                try {
                    content.readTo(output, entry.size)
                }
                catch (failure: EOFException) {
                    throw ArchiveException("Entry content is shorter than declared", failure)
                }
                if (!content.exhausted()) throw ArchiveException("Entry content is longer than declared")
            }
            output.write(TAR_ZERO_BLOCK, 0, tarPadding(entry.size).toInt())
        }
        catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun finish() {
        check(!closed) { "TAR writer is closed" }
        close()
        repeat(2) { output.write(TAR_ZERO_BLOCK) }
    }

    override fun close() {
        closed = true
    }
}
