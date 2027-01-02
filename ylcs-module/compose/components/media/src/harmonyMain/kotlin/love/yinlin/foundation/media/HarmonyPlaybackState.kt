package love.yinlin.foundation.media

import androidx.compose.runtime.Stable

@Stable
internal data class HarmonyPlaybackState(
    val playing: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val error: Throwable? = null,
)
