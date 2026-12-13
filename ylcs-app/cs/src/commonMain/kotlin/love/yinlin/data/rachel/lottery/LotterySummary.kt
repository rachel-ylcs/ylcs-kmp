package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotterySummary(val id: Long, val title: String, val deadline: Long, val state: LotteryState)
