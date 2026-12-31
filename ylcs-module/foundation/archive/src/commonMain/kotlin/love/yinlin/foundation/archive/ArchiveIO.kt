package love.yinlin.foundation.archive

import kotlinx.io.Sink
import kotlinx.io.Source

internal inline fun Source.consumeEntry(size: Long, chunk: (ByteArray, Int) -> Unit) {
    require(size >= 0)

    val bytes = ByteArray(8192)
    var remaining = size

    while (remaining > 0) {
        val count = readAtMostTo(bytes, 0, minOf(remaining, bytes.size.toLong()).toInt())
        if (count <= 0) throw ArchiveException("Entry content is shorter than declared")
        chunk(bytes, count)
        remaining -= count
    }

    if (!exhausted()) throw ArchiveException("Entry content is longer than declared")
}

internal fun requireEntry(entry: ArchiveEntry, kind: ArchiveEntry.Kind) {
    require(entry.kind == kind)
    require(entry.path.isNotEmpty() && !entry.path.startsWith('/') && '\\' !in entry.path && '\u0000' !in entry.path)
    require(entry.path.split('/').filter { it.isNotEmpty() }.none { it == ".." || it == "." || ':' in it })
    require(entry.size >= 0 && (kind != ArchiveEntry.Kind.DIRECTORY || entry.size == 0L))
}

fun ArchiveReader.copyEntryTo(index: Int, output: Sink): Long = openEntry(index).use { it.transferTo(output) }
