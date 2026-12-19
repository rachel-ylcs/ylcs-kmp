package love.yinlin.time

/**
 * 日期时间格式化器
 */
interface Formatter<T : Any> {
    fun parse(value: CharSequence): T?
    fun format(value: T): String?
}
