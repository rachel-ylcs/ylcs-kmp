@file:OptIn(
    kotlin.experimental.ExperimentalNativeApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package love.yinlin.harmony.example

import androidx.compose.runtime.Composable
import love.yinlin.compose.ComposeApplicationHost
import love.yinlin.compose.PlatformApplication
import love.yinlin.compose.install
import love.yinlin.extension.LazyReference
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value
import platform.harmony.napi.napi_throw_error
import kotlin.native.CName

private val application = ComposeApplicationHost(::CounterApplication)

private class CounterApplication : PlatformApplication<CounterApplication>(LazyReference()) {
    @Composable
    override fun Content() = CounterContent()
}

@CName("rachel_example_initialize")
fun initialize(env: napi_env?, exports: napi_value?): Boolean = try {
    application.install(checkNotNull(env), checkNotNull(exports))
    true
}
catch (failure: Throwable) {
    napi_throw_error(env, null, failure.message ?: "Could not initialize Compose")
    false
}
