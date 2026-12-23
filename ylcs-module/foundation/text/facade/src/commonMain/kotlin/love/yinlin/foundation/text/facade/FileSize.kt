package love.yinlin.foundation.text.facade

object FileSize : Facade1<Long> {
    override fun invoke(value: Long): String = when {
        value < 1024 -> "${value}B"
        value < 1024 * 1024 -> "${value / 1024}KB"
        value < 1024 * 1024 * 1024 -> "${value / (1024 * 1024)}MB"
        else -> "${value / (1024 * 1024 * 1024)}GB"
    }
}
