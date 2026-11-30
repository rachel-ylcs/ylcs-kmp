package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryList(
    val items: List<LotterySummary>,
    val nextId: Int?,
    val serverTime: Long,
)
