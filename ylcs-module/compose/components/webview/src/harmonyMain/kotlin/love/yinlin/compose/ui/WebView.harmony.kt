package love.yinlin.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import love.yinlin.compose.ui.text.Text

@Composable
actual fun WebView(state: WebViewState, modifier: Modifier, config: WebViewConfig) {
    val host = harmonyWebHost.value
    val density = LocalDensity.current.density
    var bounds by remember { mutableStateOf(Rect.Zero) }

    DisposableEffect(state, host) {
        if (host != null) state.attach(host)
        onDispose { state.release() }
    }

    LaunchedEffect(state, host, state.isActive, bounds, density, config) {
        state.layout((bounds.left / density).toDouble(), (bounds.top / density).toDouble(),
            (bounds.width / density).toDouble(), (bounds.height / density).toDouble(), config)
    }

    Box(modifier.onGloballyPositioned { bounds = it.boundsInRoot() }) {
        if (host == null) Text("当前窗口尚未安装 ArkUI WebView 宿主")
    }
}
