package love.yinlin.foundation.media

actual fun buildMusicPlayer(fetcher: MediaMetadataFetcher): MusicPlayer = MiniaudioMusicPlayer(fetcher)
