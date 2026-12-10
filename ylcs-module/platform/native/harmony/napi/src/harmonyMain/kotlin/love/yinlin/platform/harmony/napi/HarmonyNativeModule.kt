package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.reinterpret
import platform.harmony.napi.napi_throw_error

@OptIn(ExperimentalForeignApi::class)
object HarmonyNativeModule {
    fun install(environment: COpaquePointer?, exports: COpaquePointer?, configure: HarmonyNapi.(ArkValue) -> Unit): Boolean = try {
        val raw = RawHarmonyNapi(checkNotNull(environment).reinterpret())
        HarmonyNapi.withArkScope(raw) { configure(wrap(checkNotNull(exports).reinterpret())) }
        true
    }
    catch (failure: Throwable) {
        napi_throw_error(environment?.reinterpret(), null, failure.message ?: "Could not initialize the Harmony native module")
        false
    }
}
