@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
package love.yinlin.harmony

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.RachelApplication
import love.yinlin.compose.ComposeApplicationHost
import love.yinlin.compose.install
import love.yinlin.compose.ui.installHarmonyWebViewHost
import love.yinlin.platform.harmony.napi.HarmonyNativeModule
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

private val application = ComposeApplicationHost { context ->
    object : RachelApplication(context) {}
}

@CName("rachel_harmony_initialize")
fun initialize(env: COpaquePointer?, exports: COpaquePointer?): Boolean = HarmonyNativeModule.install(env, exports) { module ->
    application.install(this, module)
    installHarmonyWebViewHost(this, module)
}
