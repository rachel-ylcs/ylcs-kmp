package love.yinlin.foundation.text.diff

/**
 * 文本差异计算配置
 *
 * @param maxWork 限制行级差异的比较与遍历步数，超出时抛出 [DiffLimitExceededException]
 *
 * @param maxCharWork 限制单个区块字符差异的步数，超出时退化为整段删除与插入，并标记 `complete = false`
 */
data class DiffConfiguration(
    val maxWork: Long = 1_000_000,
    val maxCharWork: Long = 200_000,
) {
    init {
        require(maxWork > 0) { "maxWork must be positive" }
        require(maxCharWork > 0) { "maxCharWork must be positive" }
    }
}
