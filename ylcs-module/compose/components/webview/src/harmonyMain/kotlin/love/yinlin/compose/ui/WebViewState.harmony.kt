package love.yinlin.compose.ui

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import love.yinlin.extension.catchingError

@Stable
actual class WebViewState actual constructor(initUrl: String) : PlatformViewStateOwner {
    private var requestedUrl = initUrl
    private var pageUrl by mutableStateOf(initUrl)
    private var status by mutableStateOf<WebViewLoadingState>(WebViewLoadingState.Initializing)
    private var pageTitle by mutableStateOf("")
    private var backward by mutableStateOf(false)
    private var forward by mutableStateOf(false)
    private var lastError by mutableStateOf<WebViewError?>(null)
    private var session by mutableStateOf<HarmonyWebSession?>(null)

    actual override val isActive: Boolean get() = session != null
    actual var url: String
        get() = pageUrl
        set(value) {
            requestedUrl = value
            pageUrl = value
            if (value.isNotEmpty()) command("load", value)
        }
    actual val loadingState: WebViewLoadingState get() = status
    actual val title: String get() = pageTitle
    actual val icon: BitmapPainter? get() = null
    actual val canGoBack: Boolean get() = backward
    actual val canGoForward: Boolean get() = forward
    actual val error: WebViewError? get() = lastError

    private val client = object : HarmonyWebClient {
        override fun event(kind: String, value: String, code: Int, back: Boolean, forward: Boolean) {
            when (kind) {
                "begin" -> {
                    pageUrl = value
                    status = WebViewLoadingState.Loading(0f)
                    lastError = null
                }
                "progress" -> if (status is WebViewLoadingState.Loading) status = WebViewLoadingState.Loading(code.coerceIn(0, 100) / 100f)
                "end" -> {
                    pageUrl = value
                    status = WebViewLoadingState.Finished
                }
                "title" -> pageTitle = value
                "error" -> {
                    status = WebViewLoadingState.Finished
                    lastError = WebViewError(code.toLong(), value)
                }
            }
            backward = back
            this@WebViewState.forward = forward
        }
    }

    internal fun attach(host: HarmonyWebViewHost) {
        check(session == null) { "A WebViewState can only be attached to one WebView" }
        lastError = null
        status = WebViewLoadingState.Initializing
        val failed = catchingError { session = host.create(pageUrl.ifEmpty { requestedUrl }, client) }
        if (failed != null) lastError = WebViewError(-1L, failed.message.orEmpty())
    }

    internal fun layout(x: Double, y: Double, width: Double, height: Double, config: WebViewConfig) {
        session?.layout(x, y, width, height, config)
    }

    actual override fun release() {
        val active = session
        session = null
        backward = false
        forward = false
        active?.close()
    }

    actual fun goBack() = command("back")
    actual fun goForward() = command("forward")
    actual fun evaluateJavaScript(script: String) = command("script", script)

    private fun command(action: String, value: String = "") {
        val failure = catchingError { session?.command(action, value) }
        if (failure != null) lastError = WebViewError(-1L, failure.message.orEmpty())
    }
}
