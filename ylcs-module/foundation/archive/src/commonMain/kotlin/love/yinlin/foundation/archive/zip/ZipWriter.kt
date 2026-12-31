package love.yinlin.foundation.archive.zip

import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.foundation.archive.*
import love.yinlin.foundation.compression.deflate.Deflate
import love.yinlin.io.ByteArrayIO
import love.yinlin.foundation.checksum.crc32.CRC32

internal class ZipWriter(private val output: Sink) : ArchiveWriter {
    private class Record(
        val entry: ArchiveEntry,
        val name: ByteArray,
        val start: Long,
        val flags: Int,
        val method: Int,
        val crc: Int,
        val compressed: Long,
        val time: Int,
    )

    private val records = mutableListOf<Record>()
    private var position = 0L
    private var closed = false

    private fun advance(size: Long) {
        if (size >= ZIP_UINT_MAX - position) throw ArchiveException("ZIP64 output is unsupported")
        position += size
    }

    private fun write(bytes: ByteArray) {
        advance(bytes.size.toLong())
        output.write(bytes)
    }

    private fun compressorOutput(): Sink = object : RawSink {
        override fun write(source: Buffer, byteCount: Long) {
            advance(byteCount)
            output.write(source, byteCount)
        }

        override fun flush() {}
        override fun close() {}
    }.buffered()

    override fun writeEntry(entry: ArchiveEntry, content: Source) {
        requireEntry(entry, ArchiveEntry.Kind.FILE)
        zipCheck(entry.size <= Int.MAX_VALUE, "ZIP Deflate entry exceeds the supported size")
        write(entry, content)
    }

    override fun writeDirectory(entry: ArchiveEntry) {
        requireEntry(entry, ArchiveEntry.Kind.DIRECTORY)
        write(entry, null)
    }

    private fun write(entry: ArchiveEntry, content: Source?) {
        check(!closed) { "ZIP writer is closed" }
        zipCheck(records.size < 65534, "ZIP64 entry count is unsupported")
        val directory = content == null
        val name = (if (directory) entry.path.trimEnd('/') + "/" else entry.path).encodeToByteArray()
        require(directory || !entry.path.endsWith('/'))
        zipCheck(name.size in 1 .. 65535, "ZIP entry name exceeds the supported length")
        val method = if (directory) ZIP_STORE else ZIP_DEFLATE
        val flags = if (directory) ZIP_UTF8 else ZIP_UTF8 or ZIP_HAS_DESCRIPTOR
        val time = zipDosTime(entry.modifiedAt)
        val start = position
        val crc = CRC32()
        try {
            val header = ByteArrayIO(30)
            header.zipPutInt(0, ZIP_LOCAL)
            header.zipPutShort(4, 20)
            header.zipPutShort(6, flags)
            header.zipPutShort(8, method)
            header.zipPutInt(10, time)
            header.zipPutShort(26, name.size)
            write(header.bytes)
            write(name)

            val dataStart = position
            if (content != null) {
                val compressedOutput = compressorOutput()
                Deflate().newCompressor(compressedOutput).use { session ->
                    content.consumeEntry(entry.size) { bytes, count ->
                        crc.update(bytes, 0, count)
                        session.update(bytes, 0, count)
                    }
                    session.finish()
                }
                compressedOutput.flush()
            }

            val compressed = position - dataStart
            if (!directory) {
                val descriptor = ByteArrayIO(16)
                descriptor.zipPutInt(0, ZIP_DESCRIPTOR)
                descriptor.zipPutInt(4, crc.value)
                descriptor.zipPutInt(8, compressed.toInt())
                descriptor.zipPutInt(12, entry.size.toInt())
                write(descriptor.bytes)
            }
            records.add(Record(entry, name, start, flags, method, crc.value, compressed, time))
        }
        catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    private fun writeCentral(record: Record) {
        val header = ByteArrayIO(46)
        header.zipPutInt(0, ZIP_CENTRAL)
        header.zipPutShort(4, 20)
        header.zipPutShort(6, 20)
        header.zipPutShort(8, record.flags)
        header.zipPutShort(10, record.method)
        header.zipPutInt(12, record.time)
        header.zipPutInt(16, record.crc)
        header.zipPutInt(20, record.compressed.toInt())
        header.zipPutInt(24, record.entry.size.toInt())
        header.zipPutShort(28, record.name.size)
        if (record.entry.kind == ArchiveEntry.Kind.DIRECTORY) header.zipPutInt(38, 0x10)
        header.zipPutInt(42, record.start.toInt())
        write(header.bytes)
        write(record.name)
    }

    override fun finish() {
        check(!closed) { "ZIP writer is closed" }
        closed = true
        try {
            val start = position
            for (record in records) writeCentral(record)
            val end = ByteArrayIO(22)
            end.zipPutInt(0, ZIP_END)
            end.zipPutShort(8, records.size)
            end.zipPutShort(10, records.size)
            end.zipPutInt(12, (position - start).toInt())
            end.zipPutInt(16, start.toInt())
            write(end.bytes)
        }
        finally {
            close()
        }
    }

    override fun close() {
        closed = true
        records.clear()
    }
}
