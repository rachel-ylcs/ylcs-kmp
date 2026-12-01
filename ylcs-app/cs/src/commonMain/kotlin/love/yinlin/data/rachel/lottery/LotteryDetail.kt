package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryDetail(
    val lottery: Lottery,
    val entry: LotteryEntry?,
    val participantCount: Int,
)
