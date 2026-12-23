package love.yinlin.foundation.text.facade

object MediaDuration : Facade1<Long> {
    override fun invoke(value: Long): String {
        val hours = (value / (1000 * 60 * 60)).toInt()
        val minutes = (value % (1000 * 60 * 60) / (1000 * 60)).toInt()
        val seconds = (value % (1000 * 60) / 1000).toInt()
        return buildString(capacity = 8) {
            if (hours > 0) {
                if (hours < 10) {
                    append('0')
                    append('0' + hours)
                }
                else {
                    append('0' + hours / 10)
                    append('0' + hours % 10)
                }
                append(':')
            }
            if (minutes < 10) {
                append('0')
                append('0' + minutes)
            }
            else {
                append('0' + minutes / 10)
                append('0' + minutes % 10)
            }
            append(':')
            if (seconds < 10) {
                append('0')
                append('0' + seconds)
            }
            else {
                append('0' + seconds / 10)
                append('0' + seconds % 10)
            }
        }
    }
}
