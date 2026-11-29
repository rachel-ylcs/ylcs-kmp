package love.yinlin.data.douyin

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class DouyinCommentPage(
    val cursor: Int,
    val hasMore: Boolean,
    val items: List<DouyinComment>,
)
