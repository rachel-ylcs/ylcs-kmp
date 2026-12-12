package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.MainScope
import love.yinlin.extension.BaseLazyReference
import love.yinlin.extension.catchingDefault
import love.yinlin.foundation.PlatformContext
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.SandboxUri
import love.yinlin.uri.Uri
import love.yinlin.uri.toNSUrl
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSURL
import platform.UIKit.*

@Stable
@Suppress("unused")
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    constructor(self: BaseLazyReference<A>) : this(self, PlatformContext.Instance)

    @Composable
    protected open fun OverlayContent() { }

    private val scope = MainScope()

    fun buildUIViewController(): UIViewController {
        val cmpController = CMPUIViewController(
            onViewLoad = { initPoolLater(scope) }
        ) {
            ComposedLayout {
                Content()
                OverlayContent()
            }
        }
        controller = cmpController
        return cmpController
    }

    fun run() = initApplication(scope = scope)

    @OptIn(ExperimentalForeignApi::class)
    actual fun backHome() {
        // suspend 是 UIApplication 的私有选择器。iOS 没有允许普通应用主动返回系统主屏幕的公开 API
        UIApplication.sharedApplication.performSelector(NSSelectorFromString("suspend"))
    }

    actual suspend fun openUri(uri: String): Boolean = catchingDefault(false) {
        val application = UIApplication.sharedApplication
        NSURL.URLWithString(uri)?.let { url ->
            application.canOpenURL(url)
            application.openURL(url)
        } ?: false
    }

    actual suspend fun copyText(text: String): Boolean {
        UIPasteboard.generalPasteboard.setString(text)
        return true
    }

    actual fun implicitFileUri(uri: Uri): ImplicitUri = SandboxUri(uri.toNSUrl()!!)
}
