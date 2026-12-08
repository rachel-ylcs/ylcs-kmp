package love.yinlin.media.lyrics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import love.yinlin.app
import love.yinlin.compose.ApplicationWindow
import love.yinlin.compose.Colors
import love.yinlin.compose.HarmonyWindow
import love.yinlin.compose.HarmonyWindowOptions
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.coroutines.Coroutines
import love.yinlin.startup.StartupMusicPlayer

@Stable
actual class FloatingLyrics actual constructor(private val mp: StartupMusicPlayer) {
    actual var isAttached: Boolean by mutableStateOf(false)
        private set

    private var currentWindow: ApplicationWindow? = null

    actual fun attach() = Coroutines.dispatchUI {
        if (currentWindow == null) {
            val window = createWindow()
            currentWindow = window
            app.openWindow(window)
        }
    }

    actual fun detach() = Coroutines.dispatchUI {
        val window = currentWindow
        currentWindow = null
        isAttached = false
        window?.close()
    }

    actual suspend fun initDelay() {
        if (app.config.enabledFloatingLyrics && !isAttached) attach()
    }

    private fun createWindow(): ApplicationWindow = object : ApplicationWindow() {
        override val background = Colors.Transparent

        override fun uninitialize() {
            if (currentWindow === this) {
                currentWindow = null
                isAttached = false
            }
        }

        @Composable
        override fun Window(content: @Composable () -> Unit) {
            HarmonyWindow(
                options = HarmonyWindowOptions(
                    heightDp = 80,
                    bottomMarginDp = 64,
                    transparent = true,
                    touchable = false,
                    focusable = false,
                ),
                onOpen = { if (currentWindow === this) isAttached = true },
                onOpenFailed = { if (currentWindow === this) app.config.enabledFloatingLyrics = false },
                content = content,
            )
        }

        @Composable
        override fun Content() {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (mp.isInit && mp.isPlaying) {
                    mp.engine.FloatingLyricsCanvas(
                        modifier = Modifier.fillMaxSize(),
                        config = app.config.lyricsEngineConfig,
                        textStyle = Theme.typography.v6.bold,
                    )
                }
            }
        }
    }
}
