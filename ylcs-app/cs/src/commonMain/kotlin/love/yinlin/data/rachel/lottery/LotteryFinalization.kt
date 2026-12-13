package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryFinalization(
    val state: LotteryState,
    val closedAt: Long,
    val privateSeed: String,
    val sealedHash: String,
    val sealedCount: Int,
    val winners: List<LotteryWinner>?,
)
