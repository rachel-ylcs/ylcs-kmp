package love.yinlin.foundation.text.diff

/**
 * 行级差异脚本中的一行。[oldLine] 与 [newLine] 为对应文本中的 0 起始行号，不适用时为 `null`。
 */
data class DiffLine(
    val operation: DiffOperation,
    val oldLine: Int?,
    val newLine: Int?,
    val text: String,
)
