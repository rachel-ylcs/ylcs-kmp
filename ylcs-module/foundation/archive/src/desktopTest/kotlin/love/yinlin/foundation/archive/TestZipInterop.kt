package love.yinlin.foundation.archive

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.zip.Zip
import kotlin.test.*

class TestZipInterop {
    @Test
    fun consumesJdkStoreAndDeflateAndChecksCrc() {
        val data = "independent stored entry".encodeToByteArray()
        val compressed = ByteArray(70000) { (it * 31).toByte() }
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use {
            val stored = ZipEntry("store").apply {
                method = ZipEntry.STORED
                size = data.size.toLong()
                crc = CRC32().also { checksum -> checksum.update(data) }.value
            }
            it.putNextEntry(stored)
            it.write(data)
            it.closeEntry()
            it.putNextEntry(ZipEntry("压缩"))
            it.write(compressed)
            it.closeEntry()
        }
        val bytes = output.toByteArray()
        Zip().openReader(ByteArrayArchiveInput(bytes)).use {
            assertEquals(listOf("store", "压缩"), it.entries.map(ArchiveEntry::path))
            assertContentEquals(data, it.openEntry(0).use { item -> item.readByteArray() })
            assertContentEquals(compressed, it.openEntry(1).use { item -> item.readByteArray() })
        }
        val start = bytes.indices.first { index ->
            index <= bytes.size - data.size && data.indices.all { bytes[index + it] == data[it] }
        }
        bytes[start] = (bytes[start].toInt() xor 1).toByte()
        Zip().openReader(ByteArrayArchiveInput(bytes)).use {
            assertFailsWith<ArchiveException> { it.openEntry(0).use { item -> item.readByteArray() } }
        }
    }

    @Test
    fun jdkReadsArchiveGeneratedByStreamingWriter() {
        val output = Buffer()
        val data = ByteArray(140000) { (it * 3).toByte() }
        Zip().openWriter(output).use {
            it.writeDirectory(ArchiveEntry("目录/", ArchiveEntry.Kind.DIRECTORY, 0))
            it.writeEntry(ArchiveEntry("目录/file", ArchiveEntry.Kind.FILE, data.size.toLong()), Buffer().apply { write(data) })
            it.finish()
        }
        ZipInputStream(ByteArrayInputStream(output.readByteArray())).use {
            assertTrue(it.nextEntry.isDirectory)
            assertEquals("目录/file", it.nextEntry.name)
            assertContentEquals(data, it.readAllBytes())
            assertNull(it.nextEntry)
        }
    }

    @Test
    fun readsDirectoryBeforeMaximumLengthArchiveComment() {
        val output = ByteArrayOutputStream()
        val content = ByteArray(80_000) { (it % 31).toByte() }
        ZipOutputStream(output).use {
            it.setComment("x".repeat(65_535))
            it.putNextEntry(ZipEntry("data"))
            it.write(content)
            it.closeEntry()
        }
        Zip().openReader(ByteArrayArchiveInput(output.toByteArray())).use { reader ->
            assertEquals("data", reader.entries.single().path)
            assertContentEquals(content, reader.openEntry(0).use { it.readByteArray() })
        }
    }
}
