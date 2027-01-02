package love.yinlin.foundation.media

import androidx.compose.runtime.Stable
import love.yinlin.compose.data.media.MediaPlayMode

@Stable
interface MusicPlayerListener {
    fun onPositionChanged(position: Long)
    fun onMusicChanged(id: String?)
    fun onPlayModeChanged(mode: MediaPlayMode)
    fun onPlayerStop()
}
