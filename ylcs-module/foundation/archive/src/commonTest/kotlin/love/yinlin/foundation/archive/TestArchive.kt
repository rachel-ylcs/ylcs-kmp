package love.yinlin.foundation.archive

import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.tar.Tar
import love.yinlin.foundation.archive.zip.Zip
import love.yinlin.foundation.archive.zip.ZIP_DEFLATE
import love.yinlin.foundation.archive.zip.ZipEntrySource
import love.yinlin.foundation.checksum.crc32.CRC32
import love.yinlin.foundation.compression.deflate.Deflate
import kotlin.test.*
import kotlin.time.Instant

class TestArchive {
    private val formats: List<ArchiveFormat> = [Zip(), Tar()]

    @Test
    fun deflateEntryValidatesCrcAfterDrainingItsSegments() {
        val data = ByteArray(70_000) { (it % 19).toByte() }
        val compressed = Deflate().compress(data)
        val cursor = ArchiveReadCursor(ByteArrayArchiveInput(compressed))
        val incorrectCrc = CRC32().update(data, 0, data.size).value xor 1
        ZipEntrySource(cursor, compressed.size.toLong(), data.size.toLong(), incorrectCrc, ZIP_DEFLATE).buffered().use {
            assertContentEquals(data, it.readByteArray(data.size))
            assertFailsWith<ArchiveException> { it.exhausted() }
        }
    }

    @Test
    fun catalogAndSelectedReadingKeepDuplicateEntries() {
        val first = ByteArray(120000) { (it * 19).toByte() }
        val second = "银临茶舍".encodeToByteArray()
        for (format in formats) {
            val output = Buffer()
            format.openWriter(output).use {
                it.writeDirectory(ArchiveEntry("folder/", ArchiveEntry.Kind.DIRECTORY, 0))
                it.writeEntry(ArchiveEntry("folder/item", ArchiveEntry.Kind.FILE, first.size.toLong()), Buffer().apply { write(first) })
                it.writeEntry(ArchiveEntry("folder/item", ArchiveEntry.Kind.FILE, second.size.toLong()), Buffer().apply { write(second) })
                it.writeEntry(ArchiveEntry("empty", ArchiveEntry.Kind.FILE, 0), Buffer())
                it.finish()
            }
            format.openReader(ByteArrayArchiveInput(output.readByteArray())).use {
                assertEquals(listOf("folder/", "folder/item", "folder/item", "empty"), it.entries.map(ArchiveEntry::path))
                assertEquals(second.size.toLong(), it.copyEntryTo(2, output))
                assertContentEquals(second, output.readByteArray())
                assertContentEquals(first.copyOf(17), it.openEntry(1).use { entry -> entry.readByteArray(17) })
                assertEquals(0, it.openEntry(3).use { entry -> entry.readByteArray().size })
            }
        }
    }

    @Test
    fun truncationAndDeclaredSizeErrorsFailAtTheOperation() {
        for (format in formats) {
            val output = Buffer()
            format.openWriter(output).use {
                assertFailsWith<ArchiveException> {
                    it.writeEntry(ArchiveEntry("bad", ArchiveEntry.Kind.FILE, 3), Buffer().apply { write(byteArrayOf(1)) })
                }
                assertFailsWith<IllegalStateException> { it.finish() }
            }
            output.clear()
            format.openWriter(output).use { it.finish() }
            val archive = output.readByteArray()
            assertFailsWith<ArchiveException> { format.openReader(ByteArrayArchiveInput(archive.copyOf(archive.size - 1))) }
        }
    }

    @Test
    fun tarWriterRejectsSurplusBytesWithoutConsumingThem() {
        val bytes: ByteArray = [1, 2, 3]
        val content = Buffer().apply { write(bytes) }
        Tar().openWriter(Buffer()).use { writer ->
            assertFailsWith<ArchiveException> {
                writer.writeEntry(ArchiveEntry("extra", ArchiveEntry.Kind.FILE, 2), content)
            }
            assertContentEquals([3], content.readByteArray())
            assertFailsWith<IllegalStateException> { writer.finish() }
        }
    }

    @Test
    fun tarSequentialReaderHandlesPrefixesAndSkipsUnopenedContent() {
        val tar = Tar()
        val output = Buffer()
        val path = "目录/" + "长".repeat(100)
        val time = Instant.fromEpochSeconds(-2, 500_000_000)
        val data = ByteArray(13000) { it.toByte() }
        tar.openWriter(output).use {
            it.writeEntry(ArchiveEntry("skip", ArchiveEntry.Kind.FILE, 527), Buffer().apply { write(ByteArray(527)) })
            it.writeEntry(ArchiveEntry(path, ArchiveEntry.Kind.FILE, data.size.toLong(), time), Buffer().apply { write(data) })
            it.writeEntry(ArchiveEntry("next", ArchiveEntry.Kind.FILE, 1), Buffer().apply { writeByte(42) })
            it.finish()
        }
        tar.openSequentialReader(output).use {
            assertEquals("skip", it.nextEntry()?.path)
            val entry = it.nextEntry()
            assertEquals(path, entry?.path)
            assertEquals(time, entry?.modifiedAt)
            assertContentEquals(data.copyOf(13), it.openEntry().use { item -> item.readByteArray(13) })
            assertEquals("next", it.nextEntry()?.path)
            assertEquals(42.toByte(), it.openEntry().use { item -> item.readByte() })
            assertNull(it.nextEntry())
            assertNull(it.nextEntry())
        }
    }
}
