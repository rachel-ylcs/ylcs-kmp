package love.yinlin.data.bilibili

import androidx.compose.runtime.Stable
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMessage

@Stable
@Serializable
data class BilibiliSubComment(
    override val id: String, // ID
    override val user: BilibiliUserInfo, // 评论者
    override val time: LocalDateTime, // 时间
    override val location: String, // 定位
    override val content: String, // 内容
    val replyToId: String?, // 回复引用目标
) : UnifiedMessage {
    override val title: String = "" // 评论不支持标题
    override val data: UnifiedData? = null // 楼中楼没有数据
    override val medias: List<BilibiliMedia> = [] // 楼中楼不支持图片

    override fun compareTo(other: UnifiedMessage): Int = this.time.compareTo(other.time)
}
