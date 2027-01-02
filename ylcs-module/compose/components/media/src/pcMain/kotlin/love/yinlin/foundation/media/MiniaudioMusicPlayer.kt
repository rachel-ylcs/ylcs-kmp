package love.yinlin.foundation.media

import androidx.compose.runtime.Stable

@Stable
internal class MiniaudioMusicPlayer(fetcher: MediaMetadataFetcher) : PCMusicPlayer(fetcher) {
    override fun nativePlaybackStateChange(value: Int) { updatePlayback(value != 0) }
}
