package love.yinlin.compose.ui

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import love.yinlin.extension.catchingError

@Stable
actual class WebViewState actual constructor(initUrl: String) : PlatformViewState<HarmonyWebSession, WebViewParameters>() {
    private var requestedUrl = initUrl
    private var pageUrl by mutableStateOf(initUrl)
    private var status by mutableStateOf<WebViewLoadingState>(WebViewLoadingState.Initializing)
    private var pageTitle by mutableStateOf("")
    private var backward by mutableStateOf(false)
    private var forward by mutableStateOf(false)
    private var lastError by mutableStateOf<WebViewError?>(null)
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

    override fun factory(environment: PlatformViewEnvironment): HarmonyWebSession {
        val host = checkNotNull(HarmonyWebViewHost.Pool[environment.surfaceId]) { "No ArkUI WebView host for ${environment.surfaceId}" }
        lastError = null
        status = WebViewLoadingState.Initializing
        return host.create(pageUrl.ifEmpty { requestedUrl }, client(environment.onNativeFocus))
    }

    private fun client(onNativeFocus: () -> Unit) = object : HarmonyWebClient {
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
                "focus" -> onNativeFocus()
                "error" -> {
                    status = WebViewLoadingState.Finished
                    lastError = WebViewError(code.toLong(), value)
                }
            }
            backward = back
            this@WebViewState.forward = forward
        }
    }

    override fun synchronize(view: HarmonyWebSession, previous: WebViewParameters?, next: WebViewParameters) {
        view.configure(next.config)
    }

    override fun detach(view: HarmonyWebSession) {
        backward = false
        forward = false
        view.close()
    }

    actual fun goBack() = command("back")

    actual fun goForward() = command("forward")

    actual fun evaluateJavaScript(script: String) = command("script", script)

    private fun command(action: String, value: String = "") = withView { view ->
        val failure = catchingError { view.command(action, value) }
        if (failure != null) lastError = WebViewError(-1L, failure.message.orEmpty())
    }
}
