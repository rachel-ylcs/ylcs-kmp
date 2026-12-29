package love.yinlin.foundation.vfs

import love.yinlin.exception.cleaning
import kotlin.test.*

class VfsPlatformFileSystemTest {
    @Test
    fun providesFileCreationAndWorkingDirectoryManagement() {
        assertEquals('/', VfsPlatformFileSystem.PathSeparator)
        assertEquals("\n", VfsPlatformFileSystem.LineSeparator)

        val original = assertNotNull(VfsPlatformFileSystem.getCurrentDirectory())
        val base = VfsPlatformFileSystem.buildFile("/vfs-platform-test")
        if (base.existsSync()) base.deleteRecursivelySync()
        base.mkdirSync()

        cleaning({
            val directory = VfsPlatformFileSystem.buildFile(base, "sub")
            directory.mkdirSync()
            assertTrue(VfsPlatformFileSystem.setCurrentDirectory(directory))

            val current = assertNotNull(VfsPlatformFileSystem.getCurrentDirectory())
            assertEquals(directory, current)
            assertEquals("/vfs-platform-test/sub", current.path)

            val relative = VfsPlatformFileSystem.buildFile("inside.txt")
            assertEquals("/vfs-platform-test/sub/inside.txt", relative.path)
            assertTrue(relative.writeTextSync("ok"))
            assertEquals("ok", relative.readTextSync())
            assertEquals("/vfs-platform-test/sub/other.txt", VfsPlatformFileSystem.buildFile(relative, "..", "other.txt").path)

            assertFalse(VfsPlatformFileSystem.setCurrentDirectory(VfsPlatformFileSystem.buildFile("/vfs-platform-test/missing")))
            assertFalse(VfsPlatformFileSystem.setCurrentDirectory(relative))
            assertEquals(directory, VfsPlatformFileSystem.getCurrentDirectory())
        }) {
            assertTrue(VfsPlatformFileSystem.setCurrentDirectory(original))
            assertTrue(base.deleteRecursivelySync())
        }
    }
}
