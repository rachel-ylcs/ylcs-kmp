package love.yinlin.foundation.fs

import kotlinx.coroutines.test.runTest
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.writeString
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileTest {
    internal suspend fun withFileTestDirectory(block: suspend (File) -> Unit) {
        val root = if (platform in Platform.Web) File("/") else File(SystemTemporaryDirectory.toString())
        val directory = File(root, "rachel-filesystem-test-${Random.nextLong().toULong()}")
        cleaning({
            directory.mkdir()
            block(directory)
        }) {
            Coroutines.wait { check(directory.deleteRecursively()) }
        }
    }

    @Test
    fun recursivelyCountsAndDeletesNestedFilesWhileKeepingSiblings() = runTest {
        withFileTestDirectory { directory ->
            val tree = File(directory, "tree")
            val nested = File(tree, "inner", "deep")
            val file = File(nested, "message.txt")
            assertNull(file.metadata())
            nested.mkdir()
            File(tree, "empty").mkdir()

            val sibling = File(directory, "keep.txt")
            assertTrue(sibling.writeText("keep"))
            assertTrue(File(tree, "root.txt").writeText("ABC"))
            assertTrue(file.writeText("数据"))

            assertEquals(["message.txt"], nested.list().map { it.name })
            assertEquals(9L, tree.size())
            assertEquals(6L, file.fileSize())
            assertTrue(tree.deleteRecursively())
            assertFalse(tree.exists())
            assertFalse(file.exists())
            assertEquals("keep", sibling.readText())
        }
    }

    @Test
    fun copyingPreservesBytesAndEmptyWriteTruncatesThePreviousContent() = runTest {
        withFileTestDirectory { directory ->
            val source = File(directory, "source")
            val copy = File(directory, "copy")
            val data = ByteArray(130_000) { (it % 251).toByte() }
            assertTrue(source.writeByteArray(data))
            assertTrue(copy.writeByteArray(ByteArray(data.size + 1)))
            assertTrue(source.writeTo(copy))
            assertContentEquals(data, copy.readByteArray())

            assertTrue(source.writeByteArray([]))
            assertEquals(0L, source.fileSize())
            val empty: ByteArray = []
            assertContentEquals(empty, source.readByteArray())
        }
    }

    @Test
    fun appendKeepsTheExistingTextAndMissingParentRejectsWrites() = runTest {
        withFileTestDirectory { directory ->
            val file = File(directory, "log.txt")
            assertTrue(file.writeText("first"))
            file.write(append = true) { it.writeString(" + second") }
            assertEquals("first + second", file.readText())

            val missingParent = File(directory, "missing")
            assertFalse(File(missingParent, "file").writeText("fail"))
            assertFalse(missingParent.exists())
        }
    }

    @Test
    fun renamingAndMovingATreePreserveItsContentsAndRemoveTheOriginalPaths() = runTest {
        withFileTestDirectory { directory ->
            val tree = File(directory, "source")
            val nested = File(tree, "inner")
            nested.mkdir()
            File(tree, "empty").mkdir()
            val original = File(nested, "original.txt")
            assertTrue(original.writeText("nested"))
            assertTrue(File(nested, "renamed.txt").writeText("old"))

            val renamed = assertNotNull(original.rename("renamed.txt"))
            assertFalse(original.exists())
            assertEquals("nested", renamed.readText())

            val target = File(directory, "destination")
            tree.move(target)
            assertFalse(tree.exists())
            assertTrue(File(target, "empty").isDirectory())
            assertEquals("nested", File(target, "inner", "renamed.txt").readText())
        }
    }
}
