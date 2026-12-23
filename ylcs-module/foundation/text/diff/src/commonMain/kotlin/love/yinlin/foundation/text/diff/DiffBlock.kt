package love.yinlin.foundation.text.diff

/**
 * 连续的行级变更区块。
 *
 * [oldStart] 与 [newStart] 为对应文本中的 0 起始行索引；对 [DiffBlockType.Insert]，
 * [oldStart] 表示插入点。删除与插入相邻时合并为 [DiffBlockType.Replace]。
 */
data class DiffBlock(
    val type: DiffBlockType,
    val oldStart: Int,
    val newStart: Int,
    val oldLines: List<String>,
    val newLines: List<String>,
) {
    init {
        require(oldStart >= 0) { "oldStart must not be negative" }
        require(newStart >= 0) { "newStart must not be negative" }
        when (type) {
            DiffBlockType.Insert -> require(oldLines.isEmpty() && newLines.isNotEmpty()) { "Insert block must only contain new lines" }
            DiffBlockType.Delete -> require(oldLines.isNotEmpty() && newLines.isEmpty()) { "Delete block must only contain old lines" }
            DiffBlockType.Replace -> require(oldLines.isNotEmpty() && newLines.isNotEmpty()) { "Replace block must contain old and new lines" }
        }
    }

    val oldCount: Int get() = oldLines.size
    val newCount: Int get() = newLines.size
    val oldEnd: Int get() = oldStart + oldCount
    val newEnd: Int get() = newStart + newCount
    val oldText: String get() = oldLines.joinToString("\n")
    val newText: String get() = newLines.joinToString("\n")
}
