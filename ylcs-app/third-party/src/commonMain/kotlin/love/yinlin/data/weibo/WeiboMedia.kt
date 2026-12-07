package love.yinlin.data.weibo

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable
import love.yinlin.data.information.UnifiedMedia

@Stable
@Serializable
sealed interface WeiboMedia : UnifiedMedia {
    @Stable
    @Serializable
    data class Image(override val image: String, val source: String) : WeiboMedia {
        override val isVideo: Boolean = false
    }

    @Stable
    @Serializable
    data class Video(override val image: String, val video: String) : WeiboMedia {
        override val isVideo: Boolean = true
    }
}
