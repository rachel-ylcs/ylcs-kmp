package love.yinlin.data.bilibili

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class BilibiliPage(
    val cursor: String?,
    val items: List<Bilibili>,
)
