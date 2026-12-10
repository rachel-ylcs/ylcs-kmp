package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.napi_ref
import platform.harmony.napi.napi_value

@OptIn(ExperimentalForeignApi::class)
class ArkReference internal constructor(val runtime: ArkRuntime, private var reference: napi_ref?) : AutoCloseable {
    internal fun resolve(): napi_value {
        runtime.checkThread()
        return runtime.raw.resolve(checkNotNull(reference) { "The ArkTS reference is closed" })
    }

    fun <T> withValue(block: HarmonyNapi.(ArkValue) -> T): T = runtime.withHandleScope { block(resolve(this@ArkReference)) }

    override fun close() {
        val current = reference ?: return
        runtime.checkThread()
        runtime.raw.release(current)
        reference = null
    }
}
