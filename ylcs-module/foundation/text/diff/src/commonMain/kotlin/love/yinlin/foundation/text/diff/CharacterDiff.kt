package love.yinlin.foundation.text.diff

/**
 * 区块内的字符级差异
 *
 * [chunks] 为连续且合并后的片段；拼接非 [DiffOperation.Insert] 片段可还原 [oldText]
 *
 * 拼接非 [DiffOperation.Delete] 片段可还原 [newText]
 *
 * [complete] 为 `false` 表示字符计算超过工作量上限，已退化为整段删除与插入
 */
class CharacterDiff(
    val oldText: String,
    val newText: String,
    chunks: List<CharDiffChunk>,
    val complete: Boolean,
) {
    val chunks: List<CharDiffChunk> = chunks.toList()

    val isIdentical: Boolean get() = oldText == newText
    val hasChanges: Boolean get() = chunks.any { it.operation != DiffOperation.Equal }

    fun restoreOld(): String = buildString {
        for ((val operation, val text) in this@CharacterDiff.chunks) {
            if (operation != DiffOperation.Insert) append(text)
        }
    }

    fun restoreNew(): String = buildString {
        for ((val operation, val text) in this@CharacterDiff.chunks) if (operation != DiffOperation.Delete) {
            append(text)
        }
    }
}
