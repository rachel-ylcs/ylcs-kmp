package love.yinlin.data.bilibili

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class BilibiliCommentTarget(
    val oid: String,
    val type: Int
)
