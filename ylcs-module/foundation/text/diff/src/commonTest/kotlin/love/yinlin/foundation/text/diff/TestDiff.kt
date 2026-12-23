package love.yinlin.foundation.text.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TestDiff {
    @Test
    fun identicalTextProducesNoBlocks() {
        val result = Diff.compare("line1\nline2\n", "line1\nline2\n")
        assertTrue(result.isIdentical)
        assertFalse(result.hasChanges)
        assertEquals([], result.blocks)
        assertEquals(2, result.oldLineCount)
        assertEquals(2, result.newLineCount)
        assertEquals([DiffOperation.Equal, DiffOperation.Equal], result.lines.map { it.operation })
        assertFalse(result.trailingNewlineChanged)
    }

    @Test
    fun insertionDeletionAndReplacementProduceStableBlocks() {
        val insertion = Diff.compare("a\nb", "a\nx\nb")
        assertEquals([DiffBlock(DiffBlockType.Insert, 1, 1, [], ["x"])], insertion.blocks)
        assertEquals([DiffOperation.Equal, DiffOperation.Insert, DiffOperation.Equal], insertion.lines.map { it.operation })
        assertEquals(1, insertion.lines[1].newLine)
        assertEquals(null, insertion.lines[1].oldLine)

        val deletion = Diff.compare("a\nx\nb", "a\nb")
        assertEquals([DiffBlock(DiffBlockType.Delete, 1, 1, ["x"], [])], deletion.blocks)
        assertEquals([DiffOperation.Equal, DiffOperation.Delete, DiffOperation.Equal], deletion.lines.map { it.operation })

        val replacement = Diff.compare("a\nb\nc", "a\nB\nc")
        assertEquals([DiffBlock(DiffBlockType.Replace, 1, 1, ["b"], ["B"])], replacement.blocks)
        assertEquals([DiffOperation.Equal, DiffOperation.Delete, DiffOperation.Insert, DiffOperation.Equal], replacement.lines.map { it.operation })

        val multiLine = Diff.compare("a\nb\nc\nd", "a\nx\ny\nd")
        assertEquals([DiffBlock(DiffBlockType.Replace, 1, 1, ["b", "c"], ["x", "y"])], multiLine.blocks)
        assertEquals(2, multiLine.blocks.single().oldCount)
        assertEquals(2, multiLine.blocks.single().newCount)
        assertEquals(3, multiLine.blocks.single().oldEnd)
        assertEquals(3, multiLine.blocks.single().newEnd)

        val multiple = Diff.compare("a\nb\nc\nd\ne", "a\nB\nc\nD\ne")
        assertEquals(
            [
                DiffBlock(DiffBlockType.Replace, 1, 1, ["b"], ["B"]),
                DiffBlock(DiffBlockType.Replace, 3, 3, ["d"], ["D"]),
            ],
            multiple.blocks,
        )
    }

    @Test
    fun insertionsAtEdgesAndEmptyInputs() {
        assertEquals(
            [
                DiffBlock(DiffBlockType.Insert, 0, 0, [], ["x"]),
                DiffBlock(DiffBlockType.Insert, 1, 2, [], ["y"]),
            ],
            Diff.compare("a", "x\na\ny").blocks,
        )
        assertEquals([DiffBlock(DiffBlockType.Insert, 0, 0, [], ["a", "b"])], Diff.compare("", "a\nb").blocks)
        assertEquals([DiffBlock(DiffBlockType.Delete, 0, 0, ["a", "b"], [])], Diff.compare("a\nb", "").blocks)
        val empty = Diff.compare("", "")
        assertTrue(empty.isIdentical)
        assertEquals([], empty.lines)
        assertEquals([], empty.blocks)
    }

    @Test
    fun lineEndingsAndTrailingNewlineAreTracked() {
        val crlf = Diff.compare("a\r\nb\r\n", "a\nb\n")
        assertTrue(crlf.isIdentical)
        assertEquals(["a", "b"], crlf.oldLines)
        assertTrue(crlf.oldEndsWithNewline)
        assertTrue(crlf.newEndsWithNewline)

        val cr = Diff.compare("a\rb", "a\r\nb")
        assertEquals(["a", "b"], cr.oldLines)
        assertEquals(["a", "b"], cr.newLines)

        val trailing = Diff.compare("a", "a\n")
        assertEquals([], trailing.blocks)
        assertTrue(trailing.trailingNewlineChanged)
        assertFalse(trailing.isIdentical)
        assertTrue(trailing.hasChanges)
    }

    @Test
    fun lineListComparisonUsesIndexesWithoutTrailingFlags() {
        val result = Diff.compare(["a", "b", "c"], ["a", "x", "c"])
        assertEquals([DiffBlock(DiffBlockType.Replace, 1, 1, ["b"], ["x"])], result.blocks)
        assertFalse(result.oldEndsWithNewline)
        assertFalse(result.newEndsWithNewline)
        assertFalse(result.isIdentical)
    }

    @Test
    fun characterDiffTracksChangesAndRestoresBothSides() {
        val diff = Diff.characterDiff("kitten", "sitting")
        assertTrue(diff.complete)
        assertTrue(diff.hasChanges)
        assertEquals("kitten", diff.restoreOld())
        assertEquals("sitting", diff.restoreNew())
        assertEquals("kitten", diff.chunks.filter { it.operation != DiffOperation.Insert }.joinToString("") { it.text })

        val same = Diff.characterDiff("same", "same")
        assertTrue(same.complete)
        assertTrue(same.isIdentical)
        assertEquals([CharDiffChunk(DiffOperation.Equal, "same")], same.chunks)

        val empty = Diff.characterDiff("", "")
        assertEquals([], empty.chunks)
        assertTrue(empty.isIdentical)
    }

    @Test
    fun blockCharacterDiffWorksForEveryBlockType() {
        val result = Diff.compare("a\nhello world\nz", "a\nhello brave world\nz")
        val block = result.blocks.single()
        assertEquals(DiffBlockType.Replace, block.type)
        val character = result.characterDiff(block)
        assertTrue(character.complete)
        assertEquals("hello world", character.restoreOld())
        assertEquals("hello brave world", character.restoreNew())
        assertTrue(character.chunks.contains(CharDiffChunk(DiffOperation.Insert, "brave ")))

        val deletion = Diff.compare("a\nb", "a").blocks.single()
        val deleted = result.characterDiff(deletion)
        assertEquals([CharDiffChunk(DiffOperation.Delete, "b")], deleted.chunks)
        assertEquals("b", deleted.restoreOld())
        assertEquals("", deleted.restoreNew())

        val insertion = Diff.compare("a", "a\nb").blocks.single()
        val inserted = result.characterDiff(insertion)
        assertEquals([CharDiffChunk(DiffOperation.Insert, "b")], inserted.chunks)
        assertEquals("", inserted.restoreOld())
        assertEquals("b", inserted.restoreNew())
    }

    @Test
    fun characterWorkLimitDegradesToWholeReplacement() {
        val diff = Diff(DiffConfiguration(maxCharWork = 2)).characterDiff("abc", "axc")
        assertFalse(diff.complete)
        assertTrue(diff.hasChanges)
        assertEquals([CharDiffChunk(DiffOperation.Equal, "a"), CharDiffChunk(DiffOperation.Delete, "b"), CharDiffChunk(DiffOperation.Insert, "x"), CharDiffChunk(DiffOperation.Equal, "c")], diff.chunks)
        assertEquals("abc", diff.restoreOld())
        assertEquals("axc", diff.restoreNew())
    }

    @Test
    fun lineWorkLimitThrowsButTrivialInputsStillWork() {
        val limited = Diff(DiffConfiguration(maxWork = 1))
        assertFailsWith<DiffLimitExceededException> { limited.compare("a\nb\nc", "x\ny\nz") }
        assertTrue(limited.compare("a\nb\nc", "a\nb\nc").isIdentical)
        assertEquals(1, limited.compare("a\nb\nc", "a\nb\nc\nd").blocks.size)
    }

    @Test
    fun configurationAndBlockValidation() {
        assertFailsWith<IllegalArgumentException> { DiffConfiguration(maxWork = 0) }
        assertFailsWith<IllegalArgumentException> { DiffConfiguration(maxCharWork = 0) }
        assertFailsWith<IllegalArgumentException> { DiffBlock(DiffBlockType.Insert, 0, 0, ["old"], []) }
        assertFailsWith<IllegalArgumentException> { DiffBlock(DiffBlockType.Replace, -1, 0, ["old"], ["new"]) }
    }

    @Test
    fun repeatedComparisonsAreDeterministic() {
        val old = (0 ..< 200).joinToString("\n") { if (it % 7 == 0) "value-${it % 13}" else "line-$it" }
        val new = (0 ..< 200).joinToString("\n") { if (it % 5 == 0) "value-${it % 11}" else if (it % 17 == 0) "extra-$it\nline-$it" else "line-$it" }
        val first = Diff.compare(old, new)
        val second = Diff.compare(old, new)
        assertEquals(first.lines, second.lines)
        assertEquals(first.blocks, second.blocks)
        assertTrue(first.hasChanges)
        val reconstructedOld = first.lines.filter { it.operation != DiffOperation.Insert }.joinToString("\n") { it.text }
        val reconstructedNew = first.lines.filter { it.operation != DiffOperation.Delete }.joinToString("\n") { it.text }
        assertEquals(old, reconstructedOld)
        assertEquals(new, reconstructedNew)
    }
}
