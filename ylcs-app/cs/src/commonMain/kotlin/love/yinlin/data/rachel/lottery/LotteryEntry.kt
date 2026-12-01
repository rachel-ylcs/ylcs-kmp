package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryEntry(
    val uid: Int,
    val joinedAt: Long,
)
