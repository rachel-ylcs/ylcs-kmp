package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.writeString
import love.yinlin.foundation.vfs.MemoryStorage
import love.yinlin.foundation.vfs.ReadOnlyStorage
import love.yinlin.foundation.vfs.VfsPath
import love.yinlin.foundation.vfs.VfsStorage
import love.yinlin.foundation.vfs.VirtualFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class VirtualFileSystemTest {
    private fun writeFile(storage: VfsStorage, path: String, text: String) {
        storage.sink(VfsPath.parse(path), false).buffered().use { it.writeString(text) }
    }

    @Test
    fun mountsReadOnlyStoragesWithSyntheticParentDirectories() {
        val disk = MemoryStorage()
        disk.mkdir(VfsPath.parse("/docs"))
        writeFile(disk, "/docs/readme.txt", "hello")

        val vfs = VirtualFileSystem()
        vfs.mount("/assets/library", disk, readOnly = true)

        assertTrue(vfs.file("/").isDirectorySync())
        assertTrue(vfs.file("/assets").isDirectorySync())
        assertTrue(vfs.file("/assets/library").isDirectorySync())
        assertEquals(["assets"], vfs.file("/").listSync().map { it.name })
        assertEquals(["library"], vfs.file("/assets").listSync().map { it.name })
        assertEquals(["docs"], vfs.file("/assets/library").listSync().map { it.name })

        val readme = vfs.file("/assets/library/docs/readme.txt")
        assertEquals("hello", readme.readTextSync())
        assertFalse(readme.writeTextSync("changed"))
        assertEquals("hello", readme.readTextSync())
        assertFailsWith<IOException> { readme.rawSinkSync() }
        assertFailsWith<IOException> { vfs.file("/assets/library").deleteSync() }
        assertFailsWith<IOException> { vfs.file("/assets").deleteSync() }
        assertFailsWith<IOException> { vfs.file("/assets/library/new.txt").mkdirSync() }

        assertFailsWith<IllegalArgumentException> { vfs.mount("/assets/library", disk) }
        assertFailsWith<IllegalArgumentException> { vfs.mount("/", disk) }
        vfs.file("/occupied.txt").writeTextSync("x")
        assertFailsWith<IOException> { vfs.mount("/occupied.txt", disk) }
        assertFailsWith<IOException> { vfs.mount("/occupied.txt/nested", disk) }

        assertTrue(vfs.changeDirectory(VfsPath.parse("/assets/library")))
        val removed = assertNotNull(vfs.unmount("/assets/library"))
        assertTrue(removed is ReadOnlyStorage)
        assertSame(disk, (removed as ReadOnlyStorage).delegate)
        assertNull(vfs.unmount("/assets/library"))
        assertEquals("/", vfs.workingDirectory.value)
        assertNull(vfs.file("/assets/library").metadataSync())
        assertNull(vfs.file("/assets").metadataSync())
        assertEquals(["occupied.txt"], vfs.file("/").listSync().map { it.name })
    }

    @Test
    fun nestedMountsUseTheLongestPrefixAndProtectTheirParents() {
        val first = MemoryStorage()
        val second = MemoryStorage()
        writeFile(first, "/a.txt", "base")
        writeFile(second, "/b.txt", "nested")

        val vfs = VirtualFileSystem()
        vfs.mount("/data", first)
        vfs.mount("/data/sub", second)

        assertEquals("base", vfs.file("/data/a.txt").readTextSync())
        assertEquals("nested", vfs.file("/data/sub/b.txt").readTextSync())
        assertEquals(["a.txt", "sub"], vfs.file("/data").listSync().map { it.name })
        assertTrue(vfs.file("/data/sub").isDirectorySync())

        assertFailsWith<IOException> { vfs.unmount("/data") }
        assertNotNull(vfs.unmount("/data/sub"))
        assertNull(vfs.file("/data/sub").metadataSync())
        assertNotNull(vfs.unmount("/data"))
        assertNull(vfs.file("/data").metadataSync())
    }

    @Test
    fun crossMountMovesCopyThenDeleteWhileSameStorageRenames() {
        val vfs = VirtualFileSystem()
        val mounted = MemoryStorage()
        vfs.mount("/mnt", mounted)

        val source = vfs.file("/source.txt")
        assertTrue(source.writeTextSync("payload"))
        val mountedTarget = vfs.file("/mnt/source.txt")
        source.moveSync(mountedTarget)
        assertFalse(source.existsSync())
        assertEquals("payload", mountedTarget.readTextSync())
        assertEquals("payload", vfs.file("/mnt/source.txt").readTextSync())

        vfs.file("/tree/inner").mkdirSync()
        vfs.file("/tree/a.txt").writeTextSync("A")
        vfs.file("/tree/inner/b.txt").writeTextSync("B")
        vfs.file("/tree").moveSync(vfs.file("/mnt/tree"))
        assertFalse(vfs.file("/tree").existsSync())
        assertEquals("A", vfs.file("/mnt/tree/a.txt").readTextSync())
        assertEquals("B", vfs.file("/mnt/tree/inner/b.txt").readTextSync())
        assertEquals(["source.txt", "tree"], mounted.list(VfsPath.Root))

        vfs.file("/mnt/source.txt").moveSync(vfs.file("/mnt/renamed.txt"))
        assertEquals("payload", vfs.file("/mnt/renamed.txt").readTextSync())
        assertNull(vfs.file("/mnt/source.txt").metadataSync())
        assertFailsWith<IOException> { vfs.file("/mnt/renamed.txt").moveSync(vfs.file("/missing/out.txt")) }

        vfs.file("/mnt/tree").moveSync(vfs.file("/back"))
        assertFalse(vfs.file("/mnt/tree").existsSync())
        assertEquals("B", vfs.file("/back/inner/b.txt").readTextSync())
        assertEquals(["renamed.txt"], vfs.file("/mnt").listSync().map { it.name })
    }

    @Test
    fun workingDirectoryResolvesRelativePathsAndParentParts() {
        val vfs = VirtualFileSystem()
        vfs.file("/work/sub").mkdirSync()
        vfs.file("/work/file.txt").writeTextSync("x")

        assertFalse(vfs.changeDirectory(VfsPath.parse("/work/missing")))
        assertFalse(vfs.changeDirectory(VfsPath.parse("/work/file.txt")))
        assertTrue(vfs.changeDirectory(VfsPath.parse("/work/sub")))
        assertEquals("/work/sub", vfs.workingDirectory.value)
        assertEquals("/work/sub", vfs.currentDirectoryFile().path)

        val relative = vfs.file("note.txt")
        assertEquals("/work/sub/note.txt", relative.path)
        assertFalse(relative.isAbsolute)
        assertTrue(relative.writeTextSync("note"))
        assertEquals("note", relative.readTextSync())
        assertEquals("/work", vfs.file("..").path)
        assertEquals("/work/sub/other.txt", vfs.file(relative, "..", "other.txt").path)
        assertFalse(vfs.file(relative, "..", "other.txt").isAbsolute)

        val absolute = vfs.file(relative, "/rooted.txt")
        assertEquals("/rooted.txt", absolute.path)
        assertTrue(absolute.isAbsolute)
        assertTrue(vfs.setCurrentDirectory(vfs.file("/work")))
        assertEquals("/work", vfs.workingDirectory.value)
        assertEquals("x", vfs.file("file.txt").readTextSync())
    }

    @Test
    fun rootMetadataAndMountPointMovesAreConsistent() {
        val vfs = VirtualFileSystem()
        val disk = MemoryStorage()
        vfs.mount("/mnt", disk)

        assertTrue(vfs.file("/").isDirectorySync())
        assertEquals("/", vfs.file("/").path)
        assertNull(vfs.file("/").parent)

        assertFailsWith<IOException> { vfs.file("/mnt").moveSync(vfs.file("/moved")) }
        assertFailsWith<IOException> { vfs.file("/mnt").deleteSync() }
        assertFailsWith<IOException> { vfs.file("/").deleteSync() }

        val locked = VirtualFileSystem(ReadOnlyStorage(MemoryStorage()))
        assertTrue(locked.isReadOnly)
        assertTrue(VirtualFileSystem().isReadOnly.not())
        assertFailsWith<IOException> { locked.file("/x.txt").rawSinkSync() }
    }

    @Test
    fun invalidOperationsReportConsistentFailures() {
        val vfs = VirtualFileSystem()
        val file = vfs.file("/a.txt")
        assertTrue(file.writeTextSync("value"))

        assertFailsWith<IllegalArgumentException> { VfsPath.Root.relativeTo(VfsPath.parse("/other")) }
        assertFailsWith<IOException> { vfs.file("/").rawSinkSync() }
        assertFailsWith<IOException> { vfs.move(VfsPath.parse("/missing.txt"), VfsPath.parse("/target.txt")) }
        assertFailsWith<IOException> { vfs.move(VfsPath.parse("/a.txt"), VfsPath.parse("/missing/target.txt")) }
        assertFailsWith<IOException> { vfs.move(VfsPath.parse("/a.txt"), VfsPath.parse("/")) }
    }
}
