package love.yinlin.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import love.yinlin.compose.LocalHarmonySurfaceId
import love.yinlin.compose.ui.text.Text

@Composable
actual fun WebView(state: WebViewState, modifier: Modifier, config: WebViewConfig) {
    val host = LocalHarmonySurfaceId.current?.let { harmonyWebHosts[it] }
    if (host == null) {
        Box(modifier) { Text("当前窗口尚未安装 ArkUI WebView 宿主") }
    }
    else key(host) {
        PlatformViewHost(state, WebViewParameters(config), modifier)
    }
}
