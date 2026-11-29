package love.yinlin.data.douyin

import androidx.compose.runtime.Stable
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import love.yinlin.data.information.UnifiedMessage

@Stable
@Serializable
data class DouyinComment(
    override val id: String, // ID
    override val user: DouyinUserInfo, // 评论者
    override val time: LocalDateTime, // 时间
    override val location: String, // 定位
    override val content: String, // 内容
    override val medias: List<DouyinMedia>, // 媒体
    override val data: DouyinData, // 数据
    val replyToId: String?, // 回复引用目标
) : UnifiedMessage {
    override val title: String = "" // 抖音不支持标题

    override fun compareTo(other: UnifiedMessage): Int = this.time.compareTo(other.time)
}
