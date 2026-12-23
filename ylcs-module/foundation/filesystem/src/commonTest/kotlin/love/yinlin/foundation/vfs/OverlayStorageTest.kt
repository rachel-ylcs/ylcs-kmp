package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlinx.io.writeString
import love.yinlin.foundation.vfs.MemoryStorage
import love.yinlin.foundation.vfs.OverlayStorage
import love.yinlin.foundation.vfs.ReadOnlyStorage
import love.yinlin.foundation.vfs.VfsPath
import love.yinlin.foundation.vfs.VfsStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OverlayStorageTest {
    private fun createLower(): MemoryStorage = MemoryStorage().also { storage ->
        storage.mkdir(VfsPath.parse("/dir/sub"))
        writeFile(storage, "/file.txt", "lower")
        writeFile(storage, "/dir/a.txt", "A")
        writeFile(storage, "/dir/sub/b.txt", "B")
        writeFile(storage, "/plain.txt", "plain")
    }

    private fun writeFile(storage: VfsStorage, path: String, text: String, append: Boolean = false) {
        storage.sink(VfsPath.parse(path), append).buffered().use { it.writeString(text) }
    }

    private fun readFile(storage: VfsStorage, path: String): String =
        storage.source(VfsPath.parse(path)).buffered().use { it.readByteArray().decodeToString() }

    @Test
    fun readsMergeLowerAndUpperAndUpperOverridesLower() {
        val lower = createLower()
        val overlay = OverlayStorage(ReadOnlyStorage(lower))

        assertEquals("lower", readFile(overlay, "/file.txt"))
        assertTrue(overlay.metadata(VfsPath.parse("/dir"))?.isDirectory == true)
        assertEquals(["dir", "file.txt", "plain.txt"], overlay.list(VfsPath.Root))

        writeFile(overlay, "/file.txt", "upper")
        assertEquals("upper", readFile(overlay, "/file.txt"))
        assertEquals("lower", readFile(lower, "/file.txt"))

        writeFile(overlay, "/dir/upper.txt", "new")
        writeFile(overlay, "/dir/a.txt", "A-over")
        assertEquals(["a.txt", "sub", "upper.txt"], overlay.list(VfsPath.parse("/dir")))
        assertEquals("A-over", readFile(overlay, "/dir/a.txt"))
        assertEquals("A", readFile(lower, "/dir/a.txt"))
        assertEquals("B", readFile(overlay, "/dir/sub/b.txt"))
    }

    @Test
    fun appendCopiesUpLowerFileAndDeletePreventsResurrection() {
        val lower = createLower()
        val overlay = OverlayStorage(ReadOnlyStorage(lower))

        writeFile(overlay, "/file.txt", "-more", append = true)
        assertEquals("lower-more", readFile(overlay, "/file.txt"))
        assertEquals("lower", readFile(lower, "/file.txt"))
        assertTrue(overlay.metadata(VfsPath.parse("/file.txt"))?.size == "lower-more".encodeToByteArray().size.toLong())

        writeFile(overlay, "/new.txt", "n", append = true)
        assertEquals("n", readFile(overlay, "/new.txt"))

        overlay.delete(VfsPath.parse("/file.txt"))
        assertNull(overlay.metadata(VfsPath.parse("/file.txt")))
        writeFile(overlay, "/file.txt", "fresh", append = true)
        assertEquals("fresh", readFile(overlay, "/file.txt"))
        assertEquals("lower", readFile(lower, "/file.txt"))
    }

    @Test
    fun deletesHideLowerTreesAndRecreatedDirectoryStaysOpaque() {
        val lower = createLower()
        val overlay = OverlayStorage(ReadOnlyStorage(lower))

        assertFailsWith<IOException> { overlay.delete(VfsPath.parse("/dir")) }
        overlay.delete(VfsPath.parse("/dir/a.txt"))
        assertNull(overlay.metadata(VfsPath.parse("/dir/a.txt")))
        assertEquals(["sub"], overlay.list(VfsPath.parse("/dir")))

        overlay.delete(VfsPath.parse("/dir/sub/b.txt"))
        overlay.delete(VfsPath.parse("/dir/sub"))
        overlay.delete(VfsPath.parse("/dir"))
        assertNull(overlay.metadata(VfsPath.parse("/dir")))
        assertEquals(["file.txt", "plain.txt"], overlay.list(VfsPath.Root))

        overlay.mkdir(VfsPath.parse("/dir"))
        assertTrue(overlay.metadata(VfsPath.parse("/dir"))?.isDirectory == true)
        assertEquals([], overlay.list(VfsPath.parse("/dir")))
        writeFile(overlay, "/dir/fresh.txt", "fresh")
        assertEquals(["fresh.txt"], overlay.list(VfsPath.parse("/dir")))

        assertEquals(["a.txt", "sub"], lower.list(VfsPath.parse("/dir")))
        assertEquals("A", readFile(lower, "/dir/a.txt"))
        assertEquals("B", readFile(lower, "/dir/sub/b.txt"))
    }

    @Test
    fun upperFileShadowsLowerDirectoryDescendants() {
        val lower = createLower()
        val overlay = OverlayStorage(ReadOnlyStorage(lower))

        overlay.delete(VfsPath.parse("/dir/a.txt"))
        overlay.delete(VfsPath.parse("/dir/sub/b.txt"))
        overlay.delete(VfsPath.parse("/dir/sub"))
        overlay.delete(VfsPath.parse("/dir"))
        writeFile(overlay, "/dir", "file-shadow")

        val shadowed = VfsPath.parse("/dir")
        assertTrue(overlay.metadata(shadowed)?.isRegularFile == true)
        assertEquals("file-shadow", readFile(overlay, "/dir"))
        assertNull(overlay.metadata(VfsPath.parse("/dir/a.txt")))
        assertNull(overlay.metadata(VfsPath.parse("/dir/sub/b.txt")))
        assertEquals([], overlay.list(shadowed))
        assertFailsWith<IOException> { overlay.mkdir(VfsPath.parse("/dir/child")) }

        overlay.delete(VfsPath.parse("/plain.txt"))
        overlay.mkdir(VfsPath.parse("/plain.txt"))
        assertTrue(overlay.metadata(VfsPath.parse("/plain.txt"))?.isDirectory == true)
        assertFailsWith<IOException> { readFile(overlay, "/plain.txt") }
    }

    @Test
    fun movesCopyUpTreesAndRemoveTheSourceView() {
        val lower = createLower()
        val overlay = OverlayStorage(ReadOnlyStorage(lower))

        assertFailsWith<IOException> { overlay.move(VfsPath.parse("/file.txt"), VfsPath.parse("/missing/moved.txt")) }
        overlay.mkdir(VfsPath.parse("/moved"))
        overlay.move(VfsPath.parse("/file.txt"), VfsPath.parse("/moved/renamed.txt"))
        assertNull(overlay.metadata(VfsPath.parse("/file.txt")))
        assertEquals("lower", readFile(overlay, "/moved/renamed.txt"))
        assertEquals("lower", readFile(lower, "/file.txt"))

        writeFile(overlay, "/moved/existing.txt", "old")
        overlay.move(VfsPath.parse("/moved/renamed.txt"), VfsPath.parse("/moved/existing.txt"))
        assertNull(overlay.metadata(VfsPath.parse("/moved/renamed.txt")))
        assertEquals("lower", readFile(overlay, "/moved/existing.txt"))

        overlay.mkdir(VfsPath.parse("/tree"))
        overlay.move(VfsPath.parse("/dir"), VfsPath.parse("/tree/copied"))
        assertNull(overlay.metadata(VfsPath.parse("/dir")))
        assertEquals(["a.txt", "sub"], overlay.list(VfsPath.parse("/tree/copied")))
        assertEquals("A", readFile(overlay, "/tree/copied/a.txt"))
        assertEquals("B", readFile(overlay, "/tree/copied/sub/b.txt"))
        assertEquals(["a.txt", "sub"], lower.list(VfsPath.parse("/dir")))

        overlay.mkdir(VfsPath.parse("/tree2/child"))
        assertFailsWith<IOException> { overlay.move(VfsPath.parse("/tree2"), VfsPath.parse("/tree2/child/moved")) }
        writeFile(overlay, "/plain2.txt", "plain")
        assertFailsWith<IOException> { overlay.move(VfsPath.parse("/plain2.txt"), VfsPath.parse("/tree/copied")) }
        overlay.move(VfsPath.parse("/tree/copied"), VfsPath.parse("/tree/copied"))
        assertEquals("A", readFile(overlay, "/tree/copied/a.txt"))
    }

    @Test
    fun reportsReadOnlyWhenUpperCannotBeModified() {
        val lower = createLower()
        val overlay = OverlayStorage(ReadOnlyStorage(lower), ReadOnlyStorage(MemoryStorage()))

        assertTrue(overlay.isReadOnly)
        assertEquals("lower", readFile(overlay, "/file.txt"))
        assertTrue(overlay.metadata(VfsPath.parse("/file.txt"))?.isRegularFile == true)

        assertFailsWith<IOException> { overlay.sink(VfsPath.parse("/file.txt"), false) }
        assertFailsWith<IOException> { overlay.mkdir(VfsPath.parse("/new")) }
        assertFailsWith<IOException> { overlay.delete(VfsPath.parse("/file.txt")) }
        assertFailsWith<IOException> { overlay.move(VfsPath.parse("/file.txt"), VfsPath.parse("/moved.txt")) }
    }
}
