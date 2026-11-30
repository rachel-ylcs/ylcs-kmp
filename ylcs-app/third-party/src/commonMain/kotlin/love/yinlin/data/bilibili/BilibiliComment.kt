package love.yinlin.data.bilibili

import androidx.compose.runtime.Stable
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import love.yinlin.data.information.UnifiedMessage

@Stable
@Serializable
data class BilibiliComment(
    override val id: String, // ID
    override val user: BilibiliUserInfo, // 评论者
    override val time: LocalDateTime, // 时间
    override val location: String, // 定位
    override val content: String, // 内容
    override val medias: List<BilibiliMedia>, // 图片
    override val data: BilibiliData, // 数据
    val subComments: List<BilibiliSubComment>, // 楼中楼
) : UnifiedMessage {
    override val title: String = "" // 评论不支持标题

    override fun compareTo(other: UnifiedMessage): Int = this.time.compareTo(other.time)
}
