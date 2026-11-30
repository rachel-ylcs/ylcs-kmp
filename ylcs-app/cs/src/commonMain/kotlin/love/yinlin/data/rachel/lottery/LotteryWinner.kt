package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
/** awardOrder 从 0 开始，列表顺序即开奖排名。 */
data class LotteryWinner(
    val uid: Int,
    val awardOrder: Int,
)
