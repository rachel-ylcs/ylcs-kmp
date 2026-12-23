package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.readByteArray
import kotlinx.io.writeString
import love.yinlin.foundation.vfs.MemoryStorage
import love.yinlin.foundation.vfs.VfsPath
import love.yinlin.foundation.vfs.VfsStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemoryStorageTest {
    private fun read(storage: VfsStorage, path: String): String =
        storage.source(VfsPath.parse(path)).buffered().use { it.readByteArray().decodeToString() }

    private fun write(storage: VfsStorage, path: String, text: String, append: Boolean = false) {
        storage.sink(VfsPath.parse(path), append).buffered().use { it.writeString(text) }
    }

    @Test
    fun createsDirectoriesAndManagesFileContents() {
        val storage = MemoryStorage()
        val rootMetadata = assertNotNull(storage.metadata(VfsPath.Root))
        assertTrue(rootMetadata.isDirectory)
        assertFalse(rootMetadata.isRegularFile)
        assertEquals(-1L, rootMetadata.size)

        storage.mkdir(VfsPath.parse("/a/b/c"))
        storage.mkdir(VfsPath.parse("/a/b/c"))
        assertTrue(assertNotNull(storage.metadata(VfsPath.parse("/a/b"))).isDirectory)
        assertEquals(["b"], storage.list(VfsPath.parse("/a")))
        assertEquals([], storage.list(VfsPath.parse("/missing")))

        write(storage, "/a/b/file.txt", "first")
        val metadata = assertNotNull(storage.metadata(VfsPath.parse("/a/b/file.txt")))
        assertTrue(metadata.isRegularFile)
        assertEquals(5L, metadata.size)
        assertEquals("first", read(storage, "/a/b/file.txt"))

        write(storage, "/a/b/file.txt", " + second", append = true)
        assertEquals("first + second", read(storage, "/a/b/file.txt"))
        write(storage, "/a/b/file.txt", "reset")
        assertEquals("reset", read(storage, "/a/b/file.txt"))
        assertEquals(["c", "file.txt"], storage.list(VfsPath.parse("/a/b")))
    }

    @Test
    fun reportsMissingFilesAndDirectoryConflicts() {
        val storage = MemoryStorage()
        assertNull(storage.metadata(VfsPath.parse("/missing")))
        assertFailsWith<FileNotFoundException> { storage.source(VfsPath.parse("/missing")) }
        assertFailsWith<IOException> { storage.sink(VfsPath.parse("/missing/file.txt"), false) }

        write(storage, "/file", "x")
        storage.mkdir(VfsPath.parse("/dir"))
        assertFailsWith<IOException> { storage.mkdir(VfsPath.parse("/file")) }
        assertFailsWith<IOException> { storage.mkdir(VfsPath.parse("/file/child")) }
        assertFailsWith<IOException> { storage.sink(VfsPath.parse("/dir"), false) }
        assertFailsWith<IOException> { storage.source(VfsPath.parse("/dir")) }
        assertFailsWith<FileNotFoundException> { storage.source(VfsPath.parse("/file/child")) }
    }

    @Test
    fun moveReplacesFilesAndRejectsInvalidTargets() {
        val storage = MemoryStorage()
        write(storage, "/one.txt", "one")
        write(storage, "/two.txt", "two")
        storage.move(VfsPath.parse("/one.txt"), VfsPath.parse("/two.txt"))
        assertNull(storage.metadata(VfsPath.parse("/one.txt")))
        assertEquals("one", read(storage, "/two.txt"))

        storage.move(VfsPath.parse("/two.txt"), VfsPath.parse("/two.txt"))
        assertEquals("one", read(storage, "/two.txt"))

        storage.mkdir(VfsPath.parse("/dir/sub"))
        write(storage, "/dir/sub/file.txt", "nested")
        assertFailsWith<IOException> { storage.move(VfsPath.parse("/dir"), VfsPath.parse("/dir/sub/moved")) }
        assertFailsWith<IOException> { storage.move(VfsPath.parse("/two.txt"), VfsPath.parse("/missing/two.txt")) }
        assertFailsWith<FileNotFoundException> { storage.move(VfsPath.parse("/missing.txt"), VfsPath.parse("/x.txt")) }
        assertFailsWith<IOException> { storage.move(VfsPath.Root, VfsPath.parse("/x")) }
        storage.move(VfsPath.parse("/dir"), VfsPath.parse("/moved"))
        assertEquals(["moved", "two.txt"], storage.list(VfsPath.Root))
        assertEquals("nested", read(storage, "/moved/sub/file.txt"))
    }

    @Test
    fun deleteRejectsNonEmptyDirectoriesAndRoot() {
        val storage = MemoryStorage()
        storage.mkdir(VfsPath.parse("/dir/empty"))
        write(storage, "/dir/file.txt", "content")
        assertFailsWith<IOException> { storage.delete(VfsPath.parse("/dir")) }
        assertFailsWith<IOException> { storage.delete(VfsPath.Root) }

        storage.delete(VfsPath.parse("/dir/file.txt"))
        storage.delete(VfsPath.parse("/dir/missing.txt"))
        storage.delete(VfsPath.parse("/dir/empty"))
        storage.delete(VfsPath.parse("/dir"))
        assertNull(storage.metadata(VfsPath.parse("/dir")))
        assertFalse(storage.metadata(VfsPath.Root)?.isDirectory == false)
    }
}
