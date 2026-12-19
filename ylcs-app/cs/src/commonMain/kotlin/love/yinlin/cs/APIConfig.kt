package love.yinlin.cs

object APIConfig {
    const val MIN_PAGE_NUM = 20
    const val MAX_PAGE_NUM = 30
    val Int.coercePageNum: Int get() = this.coerceAtLeast(MIN_PAGE_NUM).coerceAtMost(MAX_PAGE_NUM)

    const val MAX_TOPIC_TITLE_LENGTH = 48
    const val MAX_SONG_COMMENT_LENGTH = 1024
}
