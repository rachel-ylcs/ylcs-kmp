package love.yinlin.foundation.text.diff

/**
 * 一份文本比较结果。
 *
 * [lines] 为完整的行级编辑脚本（含未变更行），[blocks] 仅包含连续的增删改区块。
 * 行文本不包含行尾换行符，末尾换行差异通过 [oldEndsWithNewline]、[newEndsWithNewline] 与
 * [trailingNewlineChanged] 表示。
 */
class DiffResult internal constructor(
    oldLines: List<String>,
    newLines: List<String>,
    lines: List<DiffLine>,
    blocks: List<DiffBlock>,
    val oldEndsWithNewline: Boolean,
    val newEndsWithNewline: Boolean,
    val configuration: DiffConfiguration,
) {
    val oldLines: List<String> = oldLines.toList()
    val newLines: List<String> = newLines.toList()
    val lines: List<DiffLine> = lines.toList()
    val blocks: List<DiffBlock> = blocks.toList()

    val oldLineCount: Int get() = oldLines.size
    val newLineCount: Int get() = newLines.size
    val trailingNewlineChanged: Boolean get() = oldEndsWithNewline != newEndsWithNewline
    val isIdentical: Boolean get() = blocks.isEmpty() && !trailingNewlineChanged
    val hasChanges: Boolean get() = !isIdentical

    fun characterDiff(block: DiffBlock): CharacterDiff = DiffEngine.diffCharacters(block.oldText, block.newText, configuration.maxCharWork)
}
