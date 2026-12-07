package love.yinlin.foundation

import kotlinx.cinterop.*
import platform.harmony.napi.*

/** 对当前 UIAbility 的 ArkTS 上下文持有强引用，直到 Provider 解绑。 */
@OptIn(ExperimentalForeignApi::class)
class HarmonyAbilityContext internal constructor(private val env: napi_env, context: napi_value) {
    private var reference: napi_ref? = memScoped {
        val result = alloc<napi_refVar>()
        check(napi_create_reference(env, context, 1U, result.ptr) == napi_ok) { "Cannot retain the UIAbilityContext" }
        checkNotNull(result.value)
    }

    /** 在 ArkTS 主线程访问上下文。传入的句柄仅在回调内有效。 */
    fun <T> withContext(block: (napi_env, napi_value) -> T): T {
        check(napiIsMainThread()) { "Access the UIAbilityContext on the ArkTS main thread" }
        val retained = checkNotNull(reference) { "The UIAbilityContext has been detached" }
        return memScoped {
            val scopeResult = alloc<napi_handle_scopeVar>()
            check(napi_open_handle_scope(env, scopeResult.ptr) == napi_ok) { "Cannot open the UIAbilityContext handle scope" }
            val scope = checkNotNull(scopeResult.value)
            try {
                val value = alloc<napi_valueVar>()
                check(napi_get_reference_value(env, retained, value.ptr) == napi_ok) { "Cannot access the UIAbilityContext" }
                block(env, checkNotNull(value.value))
            }
            finally {
                check(napi_close_handle_scope(env, scope) == napi_ok) { "Cannot close the UIAbilityContext handle scope" }
            }
        }
    }

    internal fun release() {
        val retained = reference ?: return
        check(napi_delete_reference(env, retained) == napi_ok) { "Cannot release the UIAbilityContext" }
        reference = null
    }
}
