package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable
import love.yinlin.data.rachel.profile.UserLevel

@Stable
@Serializable
/** 时间为 UTC 毫秒；accountCreatedBefore 沿用账号 createTime 的服务端本地时间格式，边界包含在内。 */
data class LotteryRules(
    val title: String,
    val description: String,
    val claimInstructions: String,
    val joinDeadline: Long,
    val scheduledDrawAt: Long,
    val minCoin: Int = 0,
    val minLevel: Int = 1,
    val accountCreatedBefore: String? = null,
    val awards: List<LotteryAward>,
) {
    /** 三项条件仅为报名门槛，不预留或扣减资产。 */
    fun eligibilityError(coin: Int, exp: Int, createTime: String): String? = when {
        coin < minCoin -> "银币未达到报名门槛"
        UserLevel.level(exp) < minLevel -> "等级未达到报名门槛"
        accountCreatedBefore != null && createTime > accountCreatedBefore -> "账号创建时间未达到报名门槛"
        else -> null
    }
}
