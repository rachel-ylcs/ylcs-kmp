package love.yinlin.foundation

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.*

@OptIn(ExperimentalForeignApi::class)
actual class PlatformContext(private val js: HarmonyNapi, private val reference: napi_ref) {
    fun <T> withContext(block: (napi_env, napi_value) -> T): T {
        check(napiIsMainThread()) { "Access the ApplicationContext on the ArkTS main thread" }
        return js.withHandleScope { block(env, resolve(reference)) }
    }
}
