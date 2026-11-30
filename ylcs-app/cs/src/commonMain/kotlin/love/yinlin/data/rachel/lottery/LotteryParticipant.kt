package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class LotteryParticipant(
    val uid: Int,
    val name: String?,
)
