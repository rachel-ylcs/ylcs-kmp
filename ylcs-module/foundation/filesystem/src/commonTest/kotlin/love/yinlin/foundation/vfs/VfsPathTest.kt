package love.yinlin.foundation.vfs

import love.yinlin.foundation.vfs.VfsPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VfsPathTest {
    @Test
    fun normalizesAndResolvesPaths() {
        assertEquals("/a/c", VfsPath.parse("/a//b/../c/./").value)
        assertEquals("/", VfsPath.parse("../../..").value)
        assertEquals("/workspace/a/b", VfsPath.parse("a/./b", VfsPath.parse("/workspace")).value)
        assertEquals("/abs/x", VfsPath.parse("\\abs\\x\\..\\x").value)
        assertEquals("/c", VfsPath.parse("a/../b/../../c").value)
        assertEquals("/a/b", VfsPath.resolve(VfsPath.parse("/a"), "b").value)
        assertEquals("/abs", VfsPath.resolve(VfsPath.parse("/a"), "../abs").value)
    }

    @Test
    fun exposesNameParentAndSegments() {
        val path = VfsPath.parse("/a/b/c.txt")
        assertEquals("c.txt", path.name)
        assertEquals("b", path.parent?.name)
        assertEquals("/a/b", path.parent.toString())
        assertEquals(["a", "b", "c.txt"], path.segments)
        assertEquals("/", VfsPath.parse("/a").parent.toString())
        assertNull(VfsPath.Root.parent)
        assertTrue(VfsPath.Root.isRoot)
        assertEquals("", VfsPath.Root.name)
        assertEquals([], VfsPath.Root.segments)
        assertFalse(path.isRoot)
    }

    @Test
    fun computesAncestryAndRelativePaths() {
        val path = VfsPath.parse("/a/b/c")
        val ancestor = VfsPath.parse("/a/b")
        assertTrue(ancestor.isAncestorOf(path))
        assertTrue(VfsPath.Root.isAncestorOf(path))
        assertFalse(path.isAncestorOf(ancestor))
        assertFalse(path.isAncestorOf(path))
        assertEquals("/c", path.relativeTo(ancestor).toString())
        assertEquals("/a/b/c", path.relativeTo(VfsPath.Root).toString())
        assertEquals("/", path.relativeTo(path).toString())
        assertEquals("/a/b/c/d", (path / "d").toString())
        assertFailsWith<IllegalArgumentException> { path.relativeTo(VfsPath.parse("/x")) }
    }

    @Test
    fun rejectsNulByteInPath() {
        assertFailsWith<IllegalArgumentException> { VfsPath.parse("/a\u0000b") }
    }
}
