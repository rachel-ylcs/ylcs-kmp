package love.yinlin.compose.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import love.yinlin.compose.LocalHarmonySurfaceId
import love.yinlin.compose.ui.tool.UnsupportedPlatformComponent

@Composable
actual fun WebView(state: WebViewState, modifier: Modifier, config: WebViewConfig) {
    val host = LocalHarmonySurfaceId.current?.let { HarmonyWebViewHost.Pool[it] }

    if (host == null) {
        UnsupportedPlatformComponent(modifier = modifier)
    }
    else {
        key(host) {
            PlatformViewHost(state = state, parameters = WebViewParameters(config), modifier = modifier)
        }
    }
}
