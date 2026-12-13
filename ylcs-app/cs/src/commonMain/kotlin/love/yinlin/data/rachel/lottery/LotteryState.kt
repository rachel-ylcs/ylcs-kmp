package love.yinlin.data.rachel.lottery

import kotlinx.serialization.Serializable

@Serializable
enum class LotteryState { OPEN, DRAWN, CANCELLED }
