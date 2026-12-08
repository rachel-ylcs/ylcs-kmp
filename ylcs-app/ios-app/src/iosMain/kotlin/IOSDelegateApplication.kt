import love.yinlin.RachelApplication
import love.yinlin.compose.screen.DeepLink
import love.yinlin.foundation.PlatformContext
import love.yinlin.uri.toUri
import platform.Foundation.NSURL
import platform.UIKit.UIViewController

@Suppress("unused")
class IOSDelegateApplication {
    private val application = object : RachelApplication(PlatformContext.Instance) {}

    fun run() = application.run()

    fun buildUIViewController(): UIViewController = application.buildUIViewController()

    fun onIOSDeepLink(uri: NSURL) = DeepLink.navigate(uri.toUri())
}
