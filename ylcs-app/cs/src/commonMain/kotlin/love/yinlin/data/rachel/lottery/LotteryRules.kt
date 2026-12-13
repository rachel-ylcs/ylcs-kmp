package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryRules(
    val title: String,
    val description: String,
    val deadline: Long,
    val minLevel: Int,
    val minCoin: Int,
    val prizes: List<LotteryPrize>,
) {
    val isValid: Boolean get() = title.isNotBlank() && title.length <= MAX_TITLE && description.length <= MAX_DESCRIPTION &&
        minLevel >= 1 && minCoin >= 0 && prizes.size in 1 .. MAX_PRIZES &&
        prizes.all { it.name.isNotBlank() && it.name.length <= MAX_PRIZE_NAME && it.count in 1 .. MAX_SLOTS } &&
        prizes.sumOf { it.count } <= MAX_SLOTS

    companion object {
        const val MAX_TITLE = 100
        const val MAX_DESCRIPTION = 2000
        const val MAX_PRIZES = 20
        const val MAX_PRIZE_NAME = 100
        const val MAX_SLOTS = 1000
    }
}
