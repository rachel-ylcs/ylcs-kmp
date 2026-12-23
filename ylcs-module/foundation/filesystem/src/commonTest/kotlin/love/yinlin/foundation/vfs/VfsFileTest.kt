package love.yinlin.foundation.vfs

import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlinx.io.writeString
import love.yinlin.foundation.vfs.VirtualFileSystem
import love.yinlin.foundation.fs.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VfsFileTest {
    @Test
    fun writesReadsAndExposesMetadataThroughFileAbstraction() {
        val vfs = VirtualFileSystem()
        val root = vfs.file("/data")
        assertFalse(root.existsSync())
        root.mkdirSync()
        assertTrue(root.isDirectorySync())
        assertFalse(root.isFileSync())

        val file = vfs.file(root, "nested", "message.txt")
        assertNull(file.metadataSync())
        assertFalse(file.writeTextSync("fail"))
        assertFalse(vfs.file("/data/nested").existsSync())
        vfs.file(root, "nested").mkdirSync()

        assertTrue(file.writeTextSync("数据"))
        assertEquals("数据", file.readTextSync())
        assertEquals(6L, file.fileSizeSync())
        val metadata = assertNotNull(file.metadataSync())
        assertTrue(metadata.isRegularFile)
        assertFalse(metadata.isDirectory)
        assertEquals(6L, metadata.size)
        assertEquals("message.txt", file.name)
        assertEquals("txt", file.extension)
        assertEquals("message", file.nameWithoutExtension)
        assertTrue(file.isAbsolute)
        assertEquals("/data/nested/message.txt", file.path)
        assertTrue(file.parent?.isDirectorySync() == true)
    }

    @Test
    fun asyncOperationsMatchSynchronousBehavior() = runTest {
        val vfs = VirtualFileSystem()
        val directory = vfs.file("/work")
        directory.mkdir()
        val file = vfs.file(directory, "note.txt")

        assertTrue(file.writeText("hello"))
        file.write(append = true) { it.writeString(" world") }
        assertEquals("hello world", file.readText())
        assertTrue(file.metadata()?.isRegularFile == true)
        assertEquals(11L, file.fileSize())
        assertEquals(["note.txt"], directory.list().map { it.name })

        val renamed = assertNotNull(file.rename("renamed.txt"))
        assertFalse(file.exists())
        assertEquals("hello world", renamed.readText())
        assertEquals(["renamed.txt"], directory.list().map { it.name })

        val target = vfs.file(directory, "target.txt")
        renamed.move(target)
        assertFalse(renamed.exists())
        assertEquals("hello world", target.readText())
        target.delete()
        assertFalse(target.exists())
        target.delete()
    }

    @Test
    fun largeBinaryRoundTripAndEmptyWrite() {
        val file = VirtualFileSystem().file("/blob.bin")
        val data = ByteArray(130_000) { (it % 251).toByte() }
        assertTrue(file.writeByteArraySync(data))
        assertContentEquals(data, file.readByteArraySync())
        assertEquals(data.size.toLong(), file.fileSizeSync())

        assertTrue(file.writeByteArraySync([]))
        assertEquals(0L, file.fileSizeSync())
        val empty: ByteArray = []
        assertContentEquals(empty, file.readByteArraySync())
    }

    @Test
    fun recursivelyCountsListsAndDeletesNestedTrees() {
        val vfs = VirtualFileSystem()
        val directory = vfs.file("/workspace")
        directory.mkdirSync()
        val tree = vfs.file(directory, "tree")
        val nested = vfs.file(tree, "inner", "deep")
        val file = vfs.file(nested, "message.txt")
        nested.mkdirSync()
        vfs.file(tree, "empty").mkdirSync()

        val sibling = vfs.file(directory, "keep.txt")
        assertTrue(sibling.writeTextSync("keep"))
        assertTrue(vfs.file(tree, "root.txt").writeTextSync("ABC"))
        assertTrue(file.writeTextSync("数据"))

        assertEquals(["message.txt"], nested.listSync().map { it.name })
        assertEquals(9L, tree.sizeSync())
        assertEquals(["empty", "inner", "root.txt"], tree.listSync().map { it.name })
        assertTrue(tree.deleteRecursivelySync())
        assertFalse(tree.existsSync())
        assertFalse(file.existsSync())
        assertEquals("keep", sibling.readTextSync())
    }

    @Test
    fun moveRenameAndIdentityRespectFileSystemBoundaries() {
        val vfs = VirtualFileSystem()
        val directory = vfs.file("/workspace")
        directory.mkdirSync()
        val tree = vfs.file(directory, "source")
        val nested = vfs.file(tree, "inner")
        nested.mkdirSync()
        vfs.file(tree, "empty").mkdirSync()
        val original = vfs.file(nested, "original.txt")
        assertTrue(original.writeTextSync("nested"))
        assertTrue(vfs.file(nested, "renamed.txt").writeTextSync("old"))

        val renamed = assertNotNull(original.renameSync("renamed.txt"))
        assertFalse(original.existsSync())
        assertEquals("nested", renamed.readTextSync())

        val target = vfs.file(directory, "destination")
        tree.moveSync(target)
        assertFalse(tree.existsSync())
        assertTrue(vfs.file(target, "empty").isDirectorySync())
        assertEquals("nested", vfs.file(target, "inner", "renamed.txt").readTextSync())

        val same = vfs.file("/workspace/destination")
        assertEquals(target, same)
        assertEquals(target.hashCode(), same.hashCode())
        assertNotEquals(target, VirtualFileSystem().file("/workspace/destination"))
        assertEquals(vfs.file("/workspace").path, vfs.file("/workspace").toString())

        val other = VirtualFileSystem()
        val otherFile = other.file("/x.txt")
        val isolated = vfs.file("/workspace/isolated.txt")
        assertTrue(isolated.writeTextSync("a"))
        assertFailsWith<IOException> { isolated.moveSync(otherFile) }

        val missingParent = vfs.file("/workspace/missing/file.txt")
        assertFailsWith<IOException> { same.moveSync(missingParent) }
    }

    @Test
    fun rootCannotBeDeletedAndExposesDirectoryMetadata() {
        val vfs = VirtualFileSystem()
        val root = vfs.file("/") as File
        assertNull(root.parent)
        assertEquals("", root.name)
        assertTrue(root.isAbsolute)
        assertTrue(root.isDirectorySync())
        assertFalse(root.isFileSync())
        assertEquals(0L, root.fileSizeSync())
        assertFailsWith<IOException> { root.deleteSync() }
        assertFalse(root.deleteRecursivelySync())
    }

    @Test
    fun sinkFlushMakesDataVisibleBeforeClose() {
        val file = VirtualFileSystem().file("/flush.txt")
        val sink = file.rawSinkSync()
        val buffer = Buffer()
        buffer.writeString("visible")
        sink.write(buffer, buffer.size)
        sink.flush()
        assertEquals("visible", file.readTextSync())
        sink.close()
        sink.close()
        assertFailsWith<IllegalStateException> { sink.flush() }
        assertFailsWith<IllegalStateException> {
            val extra = Buffer()
            extra.writeString("x")
            sink.write(extra, extra.size)
        }
        assertEquals("visible", file.readTextSync())
    }

    @Test
    fun readsRawSourceAndKeepsSiblingsIndependent() {
        val vfs = VirtualFileSystem()
        val directory = vfs.file("/dir")
        directory.mkdirSync()
        val first = vfs.file(directory, "a.txt")
        val second = vfs.file(directory, "b.txt")
        assertTrue(first.writeTextSync("alpha"))
        assertTrue(second.writeTextSync("beta"))
        val bytes = first.rawSourceSync().buffered().use { it.readByteArray() }
        assertContentEquals("alpha".encodeToByteArray(), bytes)
        assertEquals("beta", second.readTextSync())
        assertEquals("b.txt", second.name)
    }
}
