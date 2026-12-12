package love.yinlin.compose

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.BaseLazyReference
import love.yinlin.extension.catchingDefault
import love.yinlin.foundation.PlatformContext
import love.yinlin.uri.ContentUri
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.Uri
import androidx.core.net.toUri

@Stable
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    override var activity: ComponentActivity? by mutableStateOf(null)
    private val windowHosts = mutableMapOf<LifecycleOwner, AndroidApplicationWindowHost>()

    fun openWindow(window: ApplicationWindow, owner: LifecycleOwner) = Coroutines.dispatchUI {
        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) window.close()
        else {
            val host = windowHosts.getOrPut(owner) {
                AndroidApplicationWindowHost(this, owner) { windowHosts.remove(owner) }
            }
            host.open(window)
        }
    }

    @Composable
    open fun OverlayContent(activity: ComposeActivity) {}

    open fun onIntent(intent: Intent) {}

    actual fun backHome() {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        rawContext.startActivity(intent)
    }

    actual suspend fun openUri(uri: String): Boolean = catchingDefault(false) {
        val intent = Intent(Intent.ACTION_VIEW, uri.toUri())
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        rawContext.startActivity(intent)
        true
    }

    actual suspend fun copyText(text: String): Boolean = catchingDefault(false) {
        val clipboard = rawContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("", text)
        @Suppress("UsePropertyAccessSyntax")
        clipboard.setPrimaryClip(clip)
        true
    }

    actual fun implicitFileUri(uri: Uri): ImplicitUri = ContentUri(rawContext, uri.toString())
}
