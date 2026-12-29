package love.yinlin.foundation.text.diff

/**
 * 文本差异计算入口
 *
 * 行级差异使用稳定的 Myers 最短编辑脚本；变更区块内可继续计算字符级差异
 */
class Diff(val configuration: DiffConfiguration = DiffConfiguration()) {
    fun compare(old: String, new: String): DiffResult = DiffEngine.compare(
        splitLines(old),
        splitLines(new),
        old.endsWithLineBreak(),
        new.endsWithLineBreak(),
        configuration,
    )

    fun compare(oldLines: List<String>, newLines: List<String>): DiffResult = DiffEngine.compare(
        oldLines = oldLines,
        newLines = newLines,
        oldEndsWithNewline = false,
        newEndsWithNewline = false,
        configuration = configuration
    )

    fun characterDiff(old: String, new: String): CharacterDiff = DiffEngine.diffCharacters(old, new, configuration.maxCharWork)

    companion object {
        val Default: Diff = Diff()

        fun compare(old: String, new: String): DiffResult = Default.compare(old, new)
        fun compare(oldLines: List<String>, newLines: List<String>): DiffResult = Default.compare(oldLines, newLines)
        fun characterDiff(old: String, new: String): CharacterDiff = Default.characterDiff(old, new)
    }
}

private fun String.endsWithLineBreak(): Boolean = endsWith('\n') || endsWith('\r')

private fun splitLines(text: String): List<String> {
    if (text.isEmpty()) return []
    val lines: MutableList<String> = []
    var start = 0
    var index = 0

    while (index < text.length) {
        val c = text[index]
        if (c == '\r' || c == '\n') {
            lines += text.substring(start, index)
            if (c == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
            start = index + 1
        }
        index++
    }

    if (start < text.length) lines += text.substring(start)
    return lines
}
