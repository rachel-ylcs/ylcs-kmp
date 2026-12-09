package love.yinlin.foundation

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.*

/** 对当前 UIAbility 的 ArkTS 上下文持有强引用，直到 Provider 解绑。 */
@OptIn(ExperimentalForeignApi::class)
class HarmonyAbilityContext internal constructor(env: napi_env, context: napi_value) {
    private val js = HarmonyNapi(env)
    private var reference: napi_ref? = js.retain(context)

    /** 在 ArkTS 主线程访问上下文。传入的句柄仅在回调内有效。 */
    fun <T> withContext(block: (napi_env, napi_value) -> T): T {
        check(napiIsMainThread()) { "Access the UIAbilityContext on the ArkTS main thread" }
        val retained = checkNotNull(reference) { "The UIAbilityContext has been detached" }
        return js.withHandleScope { block(env, resolve(retained)) }
    }

    suspend fun <T> awaitPromise(start: HarmonyNapi.(napi_value) -> napi_value, read: HarmonyNapi.(napi_value?) -> T): T = withContext { _, context ->
        js.promise(js.start(context), read)
    }.await()

    internal fun release() {
        val retained = reference ?: return
        js.release(retained)
        reference = null
    }
}
