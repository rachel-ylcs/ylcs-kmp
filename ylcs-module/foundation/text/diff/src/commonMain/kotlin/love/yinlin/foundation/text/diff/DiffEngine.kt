package love.yinlin.foundation.text.diff

internal object DiffEngine {
    fun compare(
        oldLines: List<String>,
        newLines: List<String>,
        oldEndsWithNewline: Boolean,
        newEndsWithNewline: Boolean,
        configuration: DiffConfiguration,
    ): DiffResult {
        val oldSize = oldLines.size
        val newSize = newLines.size

        var prefix = 0
        while (prefix < oldSize && prefix < newSize && oldLines[prefix] == newLines[prefix]) prefix++

        var suffix = 0
        while (suffix < oldSize - prefix && suffix < newSize - prefix && oldLines[oldSize - 1 - suffix] == newLines[newSize - 1 - suffix]) suffix++

        val oldMiddle = oldSize - prefix - suffix
        val newMiddle = newSize - prefix - suffix
        val ranges = ArrayList<DiffEditRange>()
        if (prefix > 0) ranges += DiffEditRange(DiffEditKind.Equal, prefix)
        if (oldMiddle > 0 || newMiddle > 0) {
            ranges += MyersDiff.diff(oldMiddle, newMiddle, configuration.maxWork) { i, j -> oldLines[prefix + i] == newLines[prefix + j] }
        }
        if (suffix > 0) ranges += DiffEditRange(DiffEditKind.Equal, suffix)

        val lines = ArrayList<DiffLine>(oldSize + newSize)
        val blocks = ArrayList<DiffBlock>()
        val pendingOld = ArrayList<String>()
        val pendingNew = ArrayList<String>()
        var oldIndex = 0
        var newIndex = 0
        var blockOldStart = 0
        var blockNewStart = 0

        for (range in ranges) {
            when (range.kind) {
                DiffEditKind.Equal -> {
                    flushBlock(blocks, pendingOld, pendingNew, blockOldStart, blockNewStart)
                    repeat(range.length) {
                        lines += DiffLine(DiffOperation.Equal, oldIndex, newIndex, oldLines[oldIndex])
                        oldIndex++
                        newIndex++
                    }
                }
                DiffEditKind.Delete -> {
                    if (pendingOld.isEmpty() && pendingNew.isEmpty()) {
                        blockOldStart = oldIndex
                        blockNewStart = newIndex
                    }
                    repeat(range.length) {
                        lines += DiffLine(DiffOperation.Delete, oldIndex, null, oldLines[oldIndex])
                        pendingOld += oldLines[oldIndex]
                        oldIndex++
                    }
                }
                DiffEditKind.Insert -> {
                    if (pendingOld.isEmpty() && pendingNew.isEmpty()) {
                        blockOldStart = oldIndex
                        blockNewStart = newIndex
                    }
                    repeat(range.length) {
                        lines += DiffLine(DiffOperation.Insert, null, newIndex, newLines[newIndex])
                        pendingNew += newLines[newIndex]
                        newIndex++
                    }
                }
            }
        }
        flushBlock(blocks, pendingOld, pendingNew, blockOldStart, blockNewStart)

        return DiffResult(oldLines, newLines, lines, blocks, oldEndsWithNewline, newEndsWithNewline, configuration)
    }

    fun diffCharacters(old: String, new: String, maxWork: Long): CharacterDiff {
        if (old == new) return CharacterDiff(old, new, if (old.isEmpty()) [] else [CharDiffChunk(DiffOperation.Equal, old)], true)

        val minLength = minOf(old.length, new.length)
        var prefix = 0
        while (prefix < minLength && old[prefix] == new[prefix]) prefix++

        var suffix = 0
        while (suffix < minLength - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++

        val oldMiddle = old.length - prefix - suffix
        val newMiddle = new.length - prefix - suffix
        val ranges = MyersDiff.diffOrNull(oldMiddle, newMiddle, maxWork) { i, j -> old[prefix + i] == new[prefix + j] }
        if (ranges == null) {
            val degraded = ArrayList<CharDiffChunk>()
            appendChunk(degraded, DiffOperation.Equal, old.substring(0, prefix))
            appendChunk(degraded, DiffOperation.Delete, old.substring(prefix, old.length - suffix))
            appendChunk(degraded, DiffOperation.Insert, new.substring(prefix, new.length - suffix))
            appendChunk(degraded, DiffOperation.Equal, old.substring(old.length - suffix))
            return CharacterDiff(old, new, degraded, false)
        }

        val chunks = ArrayList<CharDiffChunk>()
        appendChunk(chunks, DiffOperation.Equal, old.substring(0, prefix))
        var oldIndex = prefix
        var newIndex = prefix
        for (range in ranges) {
            when (range.kind) {
                DiffEditKind.Equal -> {
                    appendChunk(chunks, DiffOperation.Equal, old.substring(oldIndex, oldIndex + range.length))
                    oldIndex += range.length
                    newIndex += range.length
                }
                DiffEditKind.Delete -> {
                    appendChunk(chunks, DiffOperation.Delete, old.substring(oldIndex, oldIndex + range.length))
                    oldIndex += range.length
                }
                DiffEditKind.Insert -> {
                    appendChunk(chunks, DiffOperation.Insert, new.substring(newIndex, newIndex + range.length))
                    newIndex += range.length
                }
            }
        }
        appendChunk(chunks, DiffOperation.Equal, old.substring(old.length - suffix))
        return CharacterDiff(old, new, chunks, true)
    }

    private fun flushBlock(
        blocks: MutableList<DiffBlock>,
        oldLines: MutableList<String>,
        newLines: MutableList<String>,
        oldStart: Int,
        newStart: Int,
    ) {
        if (oldLines.isEmpty() && newLines.isEmpty()) return
        val type = when {
            oldLines.isEmpty() -> DiffBlockType.Insert
            newLines.isEmpty() -> DiffBlockType.Delete
            else -> DiffBlockType.Replace
        }
        blocks += DiffBlock(type, oldStart, newStart, oldLines.toList(), newLines.toList())
        oldLines.clear()
        newLines.clear()
    }

    private fun appendChunk(chunks: MutableList<CharDiffChunk>, operation: DiffOperation, text: String) {
        if (text.isEmpty()) return
        val last = chunks.lastOrNull()
        if (last != null && last.operation == operation) chunks[chunks.lastIndex] = CharDiffChunk(operation, last.text + text)
        else chunks += CharDiffChunk(operation, text)
    }
}
