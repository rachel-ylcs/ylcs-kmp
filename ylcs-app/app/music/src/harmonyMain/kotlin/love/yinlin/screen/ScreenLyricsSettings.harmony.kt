package love.yinlin.screen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import love.yinlin.app
import love.yinlin.foundation.media.lyrics.LyricsEngineConfig

@Composable
actual fun ScreenLyricsSettings.PlatformContent() {
    val floatingLyrics = musicPlayer?.floatingLyrics ?: return

    LyricsSwitch(
        modifier = Modifier.fillMaxWidth(),
        onCheckedChange = {
            app.config.enabledFloatingLyrics = it
            floatingLyrics.check()
        }
    )
    LyricsPreview(modifier = Modifier.fillMaxWidth())
    LyricsFontSizeLayout(modifier = Modifier.fillMaxWidth())
    LyricsColorLayout(modifier = Modifier.fillMaxWidth())
}

actual fun ScreenLyricsSettings.resetLyricsSettings(newConfig: LyricsEngineConfig) {
    app.config.lyricsEngineConfig = newConfig
}
