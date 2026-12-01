package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
/** 公开快照不包含加密种子；报名截止由 serverTime 与 rules.joinDeadline 推导。 */
data class Lottery(
    val id: Int,
    val rules: LotteryRules,
    val state: LotteryState,
    val algorithmVersion: Int,
    val rulesHash: String,
    val commitment: String,
    val createdAt: Long,
    val createdBy: Int,
    val sealedAt: Long?,
    val sealedBy: Int?,
    val drawnAt: Long?,
    val drawnBy: Int?,
    val cancelledAt: Long?,
    val cancelledBy: Int?,
    val cancelReason: String?,
    val participantCount: Int?,
    val participantsHash: String?,
    val revealedSeed: String?,
    val winners: List<LotteryWinner>,
    val serverTime: Long,
) {
    val joinOpen: Boolean get() = state == LotteryState.PUBLISHED && serverTime < rules.joinDeadline
}
