package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryDetail(
    val id: Long,
    val rules: LotteryRules,
    val createdAt: Long,
    val serverTime: Long,
    val algorithm: Int,
    val publicSeed: String,
    val rulesHash: String,
    val commitment: String,
    val participants: List<Int>,
    val finalization: LotteryFinalization?,
)
