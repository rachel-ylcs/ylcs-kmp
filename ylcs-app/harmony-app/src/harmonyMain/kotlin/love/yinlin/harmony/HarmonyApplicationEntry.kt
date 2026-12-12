@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
package love.yinlin.harmony

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.RachelApplication
import love.yinlin.compose.ComposeApplicationHost
import love.yinlin.compose.install
import love.yinlin.compose.screen.DeepLink
import love.yinlin.compose.ui.installHarmonyWebViewHost
import love.yinlin.compose.ui.widget.installHarmonyQrcodeScanner
import love.yinlin.platform.harmony.napi.HarmonyNativeModule
import love.yinlin.uri.Scheme
import love.yinlin.uri.Uri
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

private val application = ComposeApplicationHost { context ->
    object : RachelApplication(context) {}
}

@CName("rachel_harmony_initialize")
fun initialize(env: COpaquePointer?, exports: COpaquePointer?): Boolean = HarmonyNativeModule.install(env, exports) { module ->
    application.install(this, module)
    installHarmonyWebViewHost(this, module)
    installHarmonyQrcodeScanner(this, module)
    export(module, "openRachelLink", 1) { args ->
        val uri = Uri.parse(readString(args[0]))
        if (uri != null && uri.scheme == Scheme.Rachel && uri.host == "yinlin.love") DeepLink.navigate(uri)
        null
    }
}
