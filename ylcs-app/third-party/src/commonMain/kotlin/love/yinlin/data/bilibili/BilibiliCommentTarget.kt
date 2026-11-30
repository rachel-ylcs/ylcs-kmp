package love.yinlin.data.bilibili

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

/**
 * 评论区定位
 *
 * 哔哩哔哩的评论分散在不同的业务对象上，动态本身并不直接承载评论，
 * 需要借助动态 `basic` 字段中的 `comment_id_str` 与 `comment_type` 定位。
 *
 * @param oid 评论区对象ID（视频为 aid，图文为 opus 内部ID）
 * @param type 评论区类型（1 视频，11 图文动态）
 */
@Stable
@Serializable
data class BilibiliCommentTarget(
    val oid: String,
    val type: Int
)
