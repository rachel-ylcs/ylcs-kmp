package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotterySummary(
    val id: Int,
    val title: String,
    val state: LotteryState,
    val joinDeadline: Long,
    val scheduledDrawAt: Long,
    val createdAt: Long,
)
