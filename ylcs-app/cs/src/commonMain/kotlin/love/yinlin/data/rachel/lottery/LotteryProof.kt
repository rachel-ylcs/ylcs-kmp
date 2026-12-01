package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
/** 报名期间名单会增长；封存后按 UID 分页拉取全部名单即可验算。 */
data class LotteryProof(
    val lottery: Lottery,
    val participants: List<LotteryParticipant>,
    val nextUid: Int?,
)
