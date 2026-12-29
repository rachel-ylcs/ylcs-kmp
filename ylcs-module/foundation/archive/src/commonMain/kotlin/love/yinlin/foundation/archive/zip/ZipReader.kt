package love.yinlin.foundation.archive.zip

import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.foundation.archive.*
import love.yinlin.io.ByteArrayIO

internal class ZipReader(private val input: ArchiveInput) : ArchiveReader {
    private class Record(
        val entry: ArchiveEntry,
        val name: ByteArray,
        val flags: Int,
        val method: Int,
        val crc: Int,
        val compressed: Long,
        val localOffset: Long,
    )

    private val directory: Long
    private val records: List<Record>
    private var closed = false
    private var active: Source? = null

    override val entries: List<ArchiveEntry>

    init {
        zipCheck(input.size >= 22, "Missing ZIP end record")
        val size = minOf(input.size, 65557L).toInt()
        val tail = if (input is ByteArrayArchiveInput) ByteArrayIO(input.bytes)
        else read(input.size - size, size)
        val tailOffset = input.size - tail.size
        val end = (tail.size - 22 downTo tail.size - size).firstOrNull {
            tail.zipInt(it) == ZIP_END && tail.zipShort(it + 20) == tail.size - it - 22
        } ?: throw ArchiveException("Missing ZIP end record")
        val count = tail.zipShort(end + 10)
        val directorySize = tail.zipLong(end + 12)
        directory = tail.zipLong(end + 16)
        zipCheck(tail.zipShort(end + 4) == 0 && tail.zipShort(end + 6) == 0 &&
            tail.zipShort(end + 8) == count, "Multi-volume ZIP is unsupported")
        zipCheck(count != 65535 && directorySize != ZIP_UINT_MAX && directory != ZIP_UINT_MAX, "ZIP64 is unsupported")
        zipCheck(directory + directorySize == tailOffset + end, "Invalid ZIP central directory bounds")
        val cursor = when {
            input is ByteArrayArchiveInput -> ArchiveReadCursor(input, directory)
            directory < tailOffset -> ArchiveReadCursor(ZipDirectoryInput(input, directory, directory + directorySize, tailOffset, tail.bytes), directory)
            else -> ArchiveReadCursor(ByteArrayArchiveInput(tail.bytes), directory - tailOffset)
        }
        val centralEnd = cursor.position + directorySize
        val header = ByteArrayIO(46)
        records = List(count) { readRecord(cursor, centralEnd, header) }
        zipCheck(cursor.position == centralEnd, "Invalid ZIP central directory size")
        entries = records.map { it.entry }
    }

    private fun read(offset: Long, size: Int): ByteArrayIO = ByteArrayIO(ArchiveReadCursor(input, offset).readExact(size))

    private fun readRecord(cursor: ArchiveReadCursor, end: Long, header: ByteArrayIO): Record {
        zipCheck(end - cursor.position >= 46, "Truncated ZIP central directory entry")
        cursor.readExact(header.bytes)
        zipCheck(header.zipInt(0) == ZIP_CENTRAL && header.zipShort(34) == 0, "Invalid ZIP central directory entry")
        val flags = header.zipShort(8)
        val method = header.zipShort(10)
        val crc = header.zipInt(16)
        val compressed = header.zipLong(20)
        val size = header.zipLong(24)
        val nameLength = header.zipShort(28)
        val extraLength = header.zipShort(30)
        val commentLength = header.zipShort(32)
        val local = header.zipLong(42)
        zipCheck(compressed != ZIP_UINT_MAX && size != ZIP_UINT_MAX && local != ZIP_UINT_MAX, "ZIP64 is unsupported")
        zipCheck(nameLength + extraLength + commentLength <= end - cursor.position, "ZIP central directory entry exceeds bounds")
        val bytes = cursor.readExact(nameLength)
        val name = zipName(bytes, flags)
        zipCheck(name.isNotEmpty() && '\u0000' !in name, "Invalid ZIP entry name")
        val attributes = header.zipInt(38)
        val unixType = if (header.zipShort(4) ushr 8 == 3) attributes ushr 28 else 0
        val kind = when {
            unixType != 0 && unixType != 4 && unixType != 8 -> ArchiveEntry.Kind.OTHER
            unixType == 4 || name.endsWith('/') || attributes and 0x10 != 0 -> ArchiveEntry.Kind.DIRECTORY
            else -> ArchiveEntry.Kind.FILE
        }
        cursor.skip((extraLength + commentLength).toLong())
        return Record(ArchiveEntry(name, kind, size, zipTime(header.zipInt(12))), bytes, flags, method, crc, compressed, local)
    }

    override fun openEntry(index: Int): Source {
        check(!closed) { "ZIP reader is closed" }
        val record = records[index]
        require(record.entry.kind == ArchiveEntry.Kind.FILE)
        zipCheck(record.flags and 0x2061 == 0, "Encrypted or patched ZIP entries are unsupported")
        zipCheck(record.method == ZIP_STORE || record.method == ZIP_DEFLATE, "Unsupported ZIP compression method")
        val headerAndNameLength = 30 + record.name.size
        zipCheck(record.localOffset <= directory - headerAndNameLength, "Invalid ZIP local header offset")
        val header = read(record.localOffset, headerAndNameLength)
        zipCheck(header.zipInt(0) == ZIP_LOCAL && header.zipShort(6) == record.flags && header.zipShort(8) == record.method, "ZIP local header differs from central directory")
        zipCheck(header.zipShort(26) == record.name.size && record.name.indices.all { header.bytes[30 + it] == record.name[it] }, "ZIP local name differs from central directory")
        val content = record.localOffset + headerAndNameLength + header.zipShort(28)
        zipCheck(content <= directory && record.compressed <= directory - content, "ZIP entry data exceeds archive bounds")
        if (record.flags and ZIP_HAS_DESCRIPTOR != 0) validateDescriptor(record, content + record.compressed)
        else {
            zipCheck(header.zipInt(14) == record.crc && header.zipLong(18) == record.compressed &&
                header.zipLong(22) == record.entry.size, "ZIP local sizes or CRC differ from central directory")
        }
        if (record.method == ZIP_STORE) zipCheck(record.compressed == record.entry.size, "ZIP stored entry sizes differ")
        else zipCheck(record.entry.size <= Int.MAX_VALUE, "ZIP Deflate entry exceeds the supported size")
        active?.close()
        return ZipEntrySource(ArchiveReadCursor(input, content), record.compressed, record.entry.size, record.crc, record.method).buffered()
            .also { active = it }
    }

    private fun validateDescriptor(record: Record, offset: Long) {
        zipCheck(directory - offset >= 12, "Truncated ZIP data descriptor")
        val descriptor = read(offset, minOf(directory - offset, 16L).toInt())
        val bare = matchesDescriptor(record, descriptor, 0)
        val signed = descriptor.size == 16 && descriptor.zipInt(0) == ZIP_DESCRIPTOR && matchesDescriptor(record, descriptor, 4)
        zipCheck(bare || signed, "ZIP data descriptor differs from central directory")
    }

    private fun matchesDescriptor(record: Record, descriptor: ByteArrayIO, start: Int): Boolean =
        descriptor.zipInt(start) == record.crc && descriptor.zipLong(start + 4) == record.compressed &&
            descriptor.zipLong(start + 8) == record.entry.size

    override fun close() {
        closed = true
        active?.close()
        active = null
    }
}
