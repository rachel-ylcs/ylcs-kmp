package love.yinlin.io

/**
 * 单次操作的增量状态。会话按顺序使用，不支持并发或重入
 *
 * [finish] 成功后会话结束，[close] 可提前终止且可重复调用
 */
interface IncrementalSession<in Input, out Result> : AutoCloseable {
    fun update(data: Input, start: Int, end: Int)
    fun finish(): Result
}
