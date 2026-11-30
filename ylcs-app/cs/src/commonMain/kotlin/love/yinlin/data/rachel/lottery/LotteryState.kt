package love.yinlin.data.rachel.lottery

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
enum class LotteryState {
    PUBLISHED, SEALED, DRAWN, CANCELLED
}
