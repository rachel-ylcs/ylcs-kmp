@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.InternalComposeUiApi::class)

package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.platform.writeHarmonyClipboardText
import kotlinx.cinterop.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.BaseLazyReference
import love.yinlin.extension.catchingDefault
import love.yinlin.foundation.HarmonyNapi
import love.yinlin.foundation.PlatformContext
import love.yinlin.uri.HarmonyFileUri
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.Uri
import platform.harmony.napi.*

@Stable
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    constructor(self: BaseLazyReference<A>) : this(self, PlatformContext.Instance)

    internal var abilityScope: CoroutineScope? = null

    @Composable
    open fun BeginContent() {}

    actual fun backHome() {
        abilityScope?.launch {
            callAbility("moveAbilityToBackground") { context -> call(context, "moveAbilityToBackground") }
        }
    }

    actual suspend fun openUri(uri: String): Boolean = callAbility("startAbility") { context ->
        val want = objectValue()
        put(want, "action", string("ohos.want.action.viewData"))
        put(want, "uri", string(uri))
        call(context, "startAbility", want)
    }

    actual suspend fun copyText(text: String): Boolean = catchingDefault(false) {
        writeHarmonyClipboardText(text)
        true
    }

    actual fun implicitFileUri(uri: Uri): ImplicitUri = HarmonyFileUri(checkNotNull(ability) { "No UIAbility is attached" }, uri.toString())

    private suspend fun callAbility(method: String, start: HarmonyNapi.(napi_value) -> napi_value): Boolean = Coroutines.main {
        val active = ability ?: return@main false
        val id = ++nextRequest
        val result = CompletableDeferred<Boolean>()
        requests[id] = result
        try {
            catchingDefault(false) {
                active.withContext { env, context ->
                    val js = HarmonyNapi(env)
                    val promise = js.start(context)
                    val data = id.toCPointer<ByteVar>()
                    val success = js.value { napi_create_function(env, method, method.length.toULong(), fulfilled, data, it) }
                    val failure = js.value { napi_create_function(env, method, method.length.toULong(), rejected, data, it) }
                    js.call(promise, "then", success, failure)
                }
                result.await()
            }
        }
        finally {
            requests.remove(id)
        }
    }

    private companion object {
        var nextRequest = 0L
        val requests = mutableMapOf<Long, CompletableDeferred<Boolean>>()
        val fulfilled = staticCFunction { env: napi_env?, info: napi_callback_info? -> PlatformApplication.complete(env, info, true) }
        val rejected = staticCFunction { env: napi_env?, info: napi_callback_info? -> PlatformApplication.complete(env, info, false) }

        fun complete(env: napi_env?, info: napi_callback_info?, success: Boolean): napi_value? = memScoped {
            val data = alloc<COpaquePointerVar>()
            if (napi_get_cb_info(env, info, null, null, null, data.ptr) == napi_ok) {
                requests[data.value.rawValue.toLong()]?.complete(success)
            }
            null
        }
    }
}
