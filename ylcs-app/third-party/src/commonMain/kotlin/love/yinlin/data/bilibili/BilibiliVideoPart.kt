package love.yinlin.data.bilibili

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class BilibiliVideoPart(
    val cid: String, // 分P标识
    val index: Int, // 索引, 从1开始
    val title: String, // 分P标题
    val duration: Long, // 时长
)
