package love.yinlin.foundation.archive.tar

import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.foundation.archive.*

internal class TarSequentialReader(input: Source) : SequentialArchiveReader {
    private val cursor = ArchiveReadCursor(input)
    private val headers = TarHeaders()
    private var current: ArchiveEntry? = null
    private var active: Source? = null
    private var remaining = 0L
    private var ended = false
    private var closed = false

    override fun nextEntry(): ArchiveEntry? {
        check(!closed) { "TAR reader is closed" }
        if (ended) return null
        try {
            active?.close()
            active = null
            current?.let {
                cursor.skip(remaining)
                cursor.skip(tarPadding(it.size))
            }
            val entry = headers.next(cursor)
            current = entry
            remaining = entry?.size ?: 0L
            ended = entry == null
            return entry
        }
        catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun openEntry(): Source {
        check(!closed && active == null) { "TAR entry has already been opened or the reader is closed" }
        val entry = checkNotNull(current) { "No current TAR entry" }
        require(entry.kind == ArchiveEntry.Kind.FILE)
        return ArchiveEntrySource(cursor, entry.size) { remaining -= it }.buffered().also { active = it }
    }

    override fun close() {
        closed = true
        active?.close()
        active = null
    }
}
