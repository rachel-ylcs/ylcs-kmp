package love.yinlin.foundation.archive

import kotlinx.io.Buffer
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.tar.Tar
import love.yinlin.foundation.archive.zip.Zip
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.vfs.MemoryStorage
import love.yinlin.foundation.vfs.VirtualFileSystem
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
import kotlin.random.Random
import kotlin.test.*

class TestArchiveFilesystem {
    @Test
    fun deflateEntryBatchesInputAndPreservesPartialReads() {
        val zip = Zip()
        val plain = Random(571).nextBytes(70_000)
        val output = Buffer()
        zip.openWriter(output).use { writer ->
            writer.writeEntry(ArchiveEntry("payload", ArchiveEntry.Kind.FILE, plain.size.toLong()), Buffer().apply { write(plain) })
            writer.finish()
        }
        val bytes = output.readByteArray()
        val data = ByteArrayArchiveInput(bytes)
        var reads = 0
        var bytesRequested = 0
        var maxRead = Int.MAX_VALUE
        val indexed = object : ArchiveInput {
            override val size: Long get() = data.size

            override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
                reads++
                bytesRequested += end - start
                return data.readAt(position, destination, start, start + minOf(maxRead, end - start))
            }
        }
        zip.openReader(indexed).use { reader ->
            reads = 0
            reader.openEntry(0).use { entry ->
                assertEquals(2, reads)
                reads = 0
                bytesRequested = 0
                assertContentEquals(plain.copyOf(17), entry.readByteArray(17))
                assertEquals(1024, bytesRequested)
                assertContentEquals(plain.copyOfRange(17, plain.size), entry.readByteArray())
                assertTrue(reads in 1 .. 10, "Compressed payload reads: $reads")
            }
        }
        maxRead = 11
        zip.openReader(indexed).use { reader ->
            reader.openEntry(0).use { entry ->
                assertContentEquals(plain, entry.readByteArray())
            }
        }
        bytes[30] = 'P'.code.toByte()
        zip.openReader(indexed).use { reader ->
            assertFailsWith<ArchiveException> { reader.openEntry(0) }
        }
    }

    @Test
    fun largeZipDirectoryBatchesReadsAndReusesTheTail() {
        val zip = Zip()
        val output = Buffer()
        zip.openWriter(output).use { writer ->
            repeat(2048) { index ->
                writer.writeDirectory(ArchiveEntry("folder/$index/", ArchiveEntry.Kind.DIRECTORY, 0))
            }
            writer.finish()
        }
        val data = ByteArrayArchiveInput(output.readByteArray())
        val tailOffset = data.size - 65557
        val calls = mutableListOf<Pair<Long, Int>>()
        var maxRead = Int.MAX_VALUE
        val indexed = object : ArchiveInput {
            override val size: Long get() = data.size

            override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
                calls.add(position to (end - start))
                return data.readAt(position, destination, start, start + minOf(maxRead, end - start))
            }
        }
        zip.openReader(indexed).use { reader ->
            assertEquals(2048, reader.entries.size)
            assertEquals("folder/0/", reader.entries.first().path)
            assertEquals("folder/2047/", reader.entries.last().path)
        }
        assertEquals(tailOffset to 65557, calls.first())
        assertTrue(calls.size in 2 .. 8)
        assertTrue(calls.drop(1).all { [position, length] -> position + length <= tailOffset })
        maxRead = 257
        zip.openReader(indexed).use { reader ->
            assertEquals(2048, reader.entries.size)
            assertEquals("folder/2047/", reader.entries.last().path)
        }
    }

    @Test
    fun readsVirtualFilesWithoutOpeningASystemPath() {
        val vfs = VirtualFileSystem()
        vfs.mount("/virtual", MemoryStorage())
        val file = vfs.file("/virtual/压缩包")
        file.writeSync { it.write(ByteArray(20000) { v -> (v % 31).toByte() }) }
        FileArchiveInput(file).use { input ->
            val target = ByteArray(7) { -1 }
            assertEquals(3, input.readAt(19997, target, 2, 7))
            assertContentEquals([-1, -1, 2, 3, 4, -1, -1], target)
            assertEquals(1, input.readAt(29, target, 1, 2))
            assertEquals(29.toByte(), target[1])
            assertEquals(-1, input.readAt(input.size, target))
            assertEquals(0, input.readAt(input.size + 1, target, 2, 2))
        }
    }

    @Test
    fun selectsAndExportsEntriesThroughFilesystem() {
        if (platform in Platform.Web) return
        val root = File(SystemTemporaryDirectory.toString(), "rachel-archive-test-${Random.nextLong().toULong()}")
        root.mkdirSync()
        try {
            val archive = File(root, "归档.archive")
            val content = File(root, "content")
            val extracted = File(root, "selected")
            val first = ByteArray(18000) { (it % 57).toByte() }
            val last = "银临茶舍".encodeToByteArray()
            val formats: List<ArchiveFormat> = [Zip(), Tar()]
            for (format in formats) {
                archive.writeSync { output ->
                    format.openWriter(output).use { writer ->
                        for ([name, bytes] in ["first" to first, "last" to last]) {
                            assertTrue(content.writeByteArraySync(bytes))
                            content.readSync { input ->
                                writer.writeEntry(ArchiveEntry(name, ArchiveEntry.Kind.FILE, bytes.size.toLong()), input)
                            }
                        }
                        writer.finish()
                    }
                }
                FileArchiveInput(archive).use { input ->
                    format.openReader(input).use { reader ->
                        assertEquals(["first", "last"], reader.entries.map(ArchiveEntry::path))
                        extracted.writeSync { reader.copyEntryTo(1, it) }
                        assertContentEquals(last, extracted.readByteArraySync())
                        assertContentEquals(first, reader.openEntry(0).use { it.readByteArray() })
                    }
                }
                val input = FileArchiveInput(archive)
                input.use { assertEquals(1, it.readAt(it.size - 1, ByteArray(1))) }
                assertFailsWith<IllegalStateException> { input.readAt(0, ByteArray(1)) }
            }
        }
        finally {
            check(root.deleteRecursivelySync())
        }
    }
}
