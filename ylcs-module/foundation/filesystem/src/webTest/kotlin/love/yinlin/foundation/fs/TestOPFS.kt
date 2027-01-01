package love.yinlin.foundation.fs

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.writeString
import love.yinlin.io.WebFileSink
import love.yinlin.platform.UnsupportedPlatformException
import kotlin.test.*

class TestOPFS {
    private val fileTest = FileTest()

    @Test
    fun rootAliasesAndNormalizedPathsResolveTheSameEntries() = runTest {
        fileTest.withFileTestDirectory { directory ->
            val root = File("/")
            assertNull(root.parent)
            assertTrue(root.isDirectory())
            assertTrue(directory in root.list())
            assertTrue(directory.name in File("").list().map { it.name })

            val nested = File(directory, "a\\图像//./child/..")
            nested.mkdir()
            assertTrue(File(directory, "a", "图像").isDirectory())
            assertFailsWith<IllegalArgumentException> { File("/../outside") }
        }
    }

    @Test
    fun listsAndMovesEmptyDirectories() = runTest {
        fileTest.withFileTestDirectory { directory ->
            val empty = File(directory, "empty")
            empty.mkdir()
            assertTrue(empty.list().isEmpty())

            val tree = File(directory, "tree")
            File(tree, "empty-child").mkdir()
            val moved = File(directory, "moved")
            tree.move(moved)

            assertNull(tree.metadata())
            assertEquals(["empty-child"], moved.list().map { it.name })
            val child = File(moved, "empty-child")
            assertTrue(child.isDirectory())
            assertTrue(child.list().isEmpty())

            val renamed = File(directory, "renamed")
            empty.move(renamed)
            assertNull(empty.metadata())
            assertTrue(renamed.isDirectory())
            assertTrue(renamed.list().isEmpty())
        }
    }

    @Test
    fun failedWriteLeavesPreviouslyCommittedDataAndReleasesWriter() = runTest {
        fileTest.withFileTestDirectory { directory ->
            val file = File(directory, "original")
            assertTrue(file.writeText("original"))
            assertFailsWith<IllegalStateException> {
                file.write {
                    it.write(ByteArray(130_000))
                    it.close()
                    error("Abort the write")
                }
            }
            assertEquals("original", file.readText())
            assertTrue(file.writeText("retry"))
            assertEquals("retry", file.readText())
        }
    }

    @Test
    fun cancelsScopedWritesAndAwaitsRawSinkCommit() = runTest {
        fileTest.withFileTestDirectory { directory ->
            val file = File(directory, "cancelled")
            assertTrue(file.writeText("kept"))
            val writing = CompletableDeferred<Unit>()
            val writer = launch {
                file.write {
                    it.writeString("discarded")
                    it.flush()
                    writing.complete(Unit)
                    awaitCancellation()
                }
            }
            writing.await()
            writer.cancelAndJoin()
            assertEquals("kept", file.readText())

            val raw = file.rawSink(append = true) as WebFileSink
            val buffer = Buffer().apply { writeString(" + raw") }
            raw.use { it.write(buffer, buffer.size) }
            raw.awaitClosed()
            assertEquals("kept + raw", file.readText())
        }
    }

    @Test
    fun cancellationAfterClosingScopedSinkPreservesCommittedData() = runTest {
        fileTest.withFileTestDirectory { directory ->
            val file = File(directory, "closed")
            assertTrue(file.writeText("kept"))
            val writer = launch {
                file.write {
                    it.writeString("discarded")
                    it.close()
                    currentCoroutineContext().cancel()
                }
            }
            writer.join()
            assertTrue(writer.isCancelled)
            assertEquals("kept", file.readText())
            assertTrue(file.writeText("retry"))
            assertEquals("retry", file.readText())
        }
    }

    @Test
    fun rejectedOpfsMovesPreserveSourceAndDestination() = runTest {
        fileTest.withFileTestDirectory { directory ->
            val source = File(directory, "source")
            val inner = File(source, "inner")
            inner.mkdir()
            val file = File(inner, "file")
            assertTrue(file.writeText("new"))
            assertFailsWith<IOException> { file.move(File(directory, "missing", "target")) }
            assertFailsWith<IllegalArgumentException> { source.move(File(source, "descendant")) }

            val target = File(directory, "target")
            assertTrue(target.writeText("old"))
            assertFailsWith<IllegalStateException> { source.move(target) }
            assertEquals("new", file.readText())
            assertEquals("old", target.readText())
        }
    }

    @Test
    fun synchronousFileSystemEntryPointsReportUnsupported() {
        val file = File("browser")
        assertFailsWith<UnsupportedPlatformException> { file.metadataSync() }
        assertFailsWith<UnsupportedPlatformException> { file.mkdirSync() }
        assertFailsWith<UnsupportedPlatformException> { file.deleteSync() }
        assertFailsWith<UnsupportedPlatformException> { file.moveSync(File("other")) }
        assertFailsWith<UnsupportedPlatformException> { file.listSync() }
        assertFailsWith<UnsupportedPlatformException> { file.rawSourceSync() }
        assertFailsWith<UnsupportedPlatformException> { file.rawSinkSync() }
    }
}
