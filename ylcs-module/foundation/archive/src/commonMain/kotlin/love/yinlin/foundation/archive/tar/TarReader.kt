package love.yinlin.foundation.archive.tar

import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.foundation.archive.*

internal class TarReader(private val input: ArchiveInput) : ArchiveReader {
    private val offsets: MutableList<Long> = []
    private var active: Source? = null
    private var closed = false

    override val entries: List<ArchiveEntry> = buildList {
        val cursor = ArchiveReadCursor(input)
        val headers = TarHeaders()

        while (true) {
            val entry = headers.next(cursor) ?: break
            add(entry)
            offsets.add(cursor.position)
            cursor.skip(entry.size)
            cursor.skip(TarHeaders.tarPadding(entry.size))
        }
    }

    override fun openEntry(index: Int): Source {
        check(!closed) { "TAR reader is closed" }

        (val kind, val size) = entries[index]
        require(kind == ArchiveEntry.Kind.FILE)

        active?.close()
        return ArchiveEntrySource(ArchiveReadCursor(input, offsets[index]), size).buffered().also { active = it }
    }

    override fun close() {
        closed = true
        active?.close()
        active = null
    }
}
