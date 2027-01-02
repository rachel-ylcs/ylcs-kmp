package love.yinlin.foundation.media.lyrics

import androidx.compose.runtime.Stable
import love.yinlin.startup.StartupMusicPlayer

@Stable
expect class FloatingLyrics(mp: StartupMusicPlayer) {
    var isAttached: Boolean
        private set

    fun attach()

    fun detach()

    suspend fun initDelay()
}
