@file:OptIn(
    kotlin.experimental.ExperimentalNativeApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package love.yinlin.harmony

import love.yinlin.RachelApplication
import love.yinlin.compose.ComposeApplicationHost
import love.yinlin.compose.install
import love.yinlin.compose.ui.installHarmonyWebViewHost
import love.yinlin.foundation.PlatformContext
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value
import platform.harmony.napi.napi_throw_error
import kotlin.native.CName

private val application = ComposeApplicationHost {
    object : RachelApplication(PlatformContext.Instance) {}
}

@CName("rachel_harmony_initialize")
fun initialize(env: napi_env?, exports: napi_value?): Boolean = try {
    val environment = checkNotNull(env)
    val module = checkNotNull(exports)
    application.install(environment, module)
    installHarmonyWebViewHost(environment, module)
    true
}
catch (failure: Throwable) {
    napi_throw_error(env, null, failure.message ?: "Could not initialize Rachel")
    false
}
