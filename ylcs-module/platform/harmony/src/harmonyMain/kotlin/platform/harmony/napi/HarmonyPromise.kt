@file:OptIn(ExperimentalForeignApi::class)
package platform.harmony.napi

import kotlinx.cinterop.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.io.IOException
import love.yinlin.extension.cleaning

private val pendingPromises = mutableMapOf<Long, (HarmonyNapi, Boolean, napi_value?) -> Unit>()
private var nextPromiseId = 0L

@ExperimentalForeignApi
class HarmonyPromise<T> internal constructor(private val id: Long, private val result: CompletableDeferred<T>) {
    /** 停止等待结果，并在底层 Promise 完成时忽略其回调。 */
    fun cancel() {
        check(napiIsMainThread()) { "Cancel the Node-API promise on the ArkTS main thread" }
        pendingPromises.remove(id)
        result.cancel()
    }

    suspend fun await(): T {
        check(napiIsMainThread()) { "Await the Node-API promise on the ArkTS main thread" }
        return cleaning({
            result.await()
        }) {
            pendingPromises.remove(id)
        }
    }
}

@ExperimentalForeignApi
fun <T> HarmonyNapi.promise(promise: napi_value, read: HarmonyNapi.(napi_value?) -> T): HarmonyPromise<T> {
    check(napiIsMainThread()) { "Register the Node-API promise on the ArkTS main thread" }
    val id = ++nextPromiseId
    val result = CompletableDeferred<T>()
    pendingPromises[id] = { js, success, argument ->
        try {
            if (!success) {
                val message = argument?.let { runCatching { js.readString(js.property(it, "message")) }.getOrNull() }
                throw IOException(message ?: "OpenHarmony operation was rejected")
            }
            result.complete(js.read(argument))
        }
        catch (failure: Throwable) {
            result.completeExceptionally(failure)
        }
    }
    try {
        val data = id.toCPointer<ByteVar>()
        val resolve = value { napi_create_function(env, "resolve", 7UL, promiseFulfilled, data, it) }
        val reject = value { napi_create_function(env, "reject", 6UL, promiseRejected, data, it) }
        call(promise, "then", resolve, reject)
        return HarmonyPromise(id, result)
    }
    catch (failure: Throwable) {
        pendingPromises.remove(id)
        throw failure
    }
}

private val promiseFulfilled = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    completePromise(env, info, true)
}

private val promiseRejected = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    completePromise(env, info, false)
}

private fun completePromise(env: napi_env?, info: napi_callback_info?, success: Boolean): napi_value? = memScoped {
    if (env == null) return@memScoped null
    val argument = alloc<napi_valueVar>()
    val count = alloc<ULongVar> { value = 1UL }
    val data = alloc<COpaquePointerVar>()
    if (napi_get_cb_info(env, info, count.ptr, argument.ptr, null, data.ptr) == napi_ok) {
        pendingPromises.remove(data.value.rawValue.toLong())?.invoke(HarmonyNapi(env), success, if (count.value == 1UL) argument.value else null)
    }
    null
}
