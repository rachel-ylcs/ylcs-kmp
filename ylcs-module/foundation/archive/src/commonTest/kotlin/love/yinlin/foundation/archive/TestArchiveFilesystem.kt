package love.yinlin.foundation.archive

import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.tar.Tar
import love.yinlin.foundation.archive.zip.Zip
import love.yinlin.foundation.fs.File
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
import kotlin.random.Random
import kotlin.test.*

class TestArchiveFilesystem {
    @Test
    fun selectsAndExportsEntriesThroughFilesystem() {
        if (platform in Platform.Web) return
        val root = File(SystemTemporaryDirectory.toString(), "rachel-archive-test-${Random.nextLong().toULong()}")
        root.mkdirSync()
        try {
            val archive = File(root, "archive")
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
            }
        }
        finally {
            check(root.deleteRecursivelySync())
        }
    }
}
