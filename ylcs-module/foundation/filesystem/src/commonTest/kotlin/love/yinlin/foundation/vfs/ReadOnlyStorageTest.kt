package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlinx.io.writeString
import love.yinlin.foundation.vfs.MemoryStorage
import love.yinlin.foundation.vfs.ReadOnlyStorage
import love.yinlin.foundation.vfs.VfsPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ReadOnlyStorageTest {
    @Test
    fun delegatesReadsAndRejectsAllMutations() {
        val delegate = MemoryStorage()
        val root = VfsPath.Root
        delegate.mkdir(VfsPath.parse("/docs"))
        delegate.sink(VfsPath.parse("/docs/readme.txt"), false).buffered().use { it.writeString("hello") }

        val readOnly = ReadOnlyStorage(delegate)
        assertTrue(readOnly.isReadOnly)
        assertTrue(readOnly.metadata(VfsPath.parse("/docs/readme.txt"))?.isRegularFile == true)
        assertEquals(["docs"], readOnly.list(root))
        val content = readOnly.source(VfsPath.parse("/docs/readme.txt")).buffered().use { it.readByteArray().decodeToString() }
        assertEquals("hello", content)

        assertFailsWith<IOException> { readOnly.sink(VfsPath.parse("/docs/readme.txt"), false) }
        assertFailsWith<IOException> { readOnly.sink(VfsPath.parse("/new.txt"), true) }
        assertFailsWith<IOException> { readOnly.mkdir(VfsPath.parse("/new")) }
        assertFailsWith<IOException> { readOnly.delete(VfsPath.parse("/docs/readme.txt")) }
        assertFailsWith<IOException> { readOnly.move(VfsPath.parse("/docs/readme.txt"), VfsPath.parse("/moved.txt")) }

        assertEquals(["readme.txt"], delegate.list(VfsPath.parse("/docs")))
        val untouched = delegate.source(VfsPath.parse("/docs/readme.txt")).buffered().use { it.readByteArray().decodeToString() }
        assertEquals("hello", untouched)
    }
}
