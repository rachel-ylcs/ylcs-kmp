@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.*
import platform.harmony.napi.*
import kotlin.coroutines.cancellation.CancellationException

private class ArkCallback(val arity: Int, val call: HarmonyNapi.(List<ArkValue>) -> ArkValue?)

internal fun createArkFunction(raw: RawHarmonyNapi, name: String, arity: Int, action: HarmonyNapi.(List<ArkValue>) -> ArkValue?): napi_value {
    require(arity >= 0)
    val callback = StableRef.create(ArkCallback(arity, action))
    return try {
        val function = raw.value { napi_create_function(raw.env, name, name.encodeToByteArray().size.toULong(), invokeCallback, callback.asCPointer(), it) }
        raw.checkStatus(napi_add_finalizer(raw.env, function, callback.asCPointer(), finalizeCallback, null, null))
        function
    }
    catch (failure: Throwable) {
        callback.dispose()
        throw failure
    }
}

private val finalizeCallback = staticCFunction { _: napi_env?, data: COpaquePointer?, _: COpaquePointer? ->
    data?.asStableRef<ArkCallback>()?.dispose()
    Unit
}

private val invokeCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    try {
        memScoped {
            val raw = RawHarmonyNapi(checkNotNull(env))
            val data = alloc<COpaquePointerVar>()
            raw.checkStatus(napi_get_cb_info(env, info, null, null, null, data.ptr))
            val callback = checkNotNull(data.value).asStableRef<ArkCallback>().get()
            val count = alloc<ULongVar> { value = callback.arity.toULong() }
            val arguments = allocArray<napi_valueVar>(callback.arity.coerceAtLeast(1))
            raw.checkStatus(napi_get_cb_info(env, info, count.ptr, arguments, null, null))
            require(count.value >= callback.arity.toULong()) { "Expected at least ${callback.arity} ArkTS arguments" }
            HarmonyNapi.withArkScope(raw) {
                val values = List(callback.arity) { wrap(checkNotNull(arguments[it])) }
                callback.call(this, values)?.let(::unwrap)
            }
        }
    }
    catch (failure: Throwable) {
        napi_throw_error(env, null, failure.message ?: "Harmony native callback failed")
        null
    }
}

internal fun installCleanup(raw: RawHarmonyNapi, action: () -> Unit) {
    val callback = StableRef.create(action)
    try {
        raw.checkStatus(napi_add_env_cleanup_hook(raw.env, invokeCleanup, callback.asCPointer()))
    }
    catch (failure: Throwable) {
        callback.dispose()
        throw failure
    }
}

private val invokeCleanup = staticCFunction { data: COpaquePointer? ->
    data?.asStableRef<() -> Unit>()?.let { callback ->
        try { callback.get().invoke() }
        catch (failure: CancellationException) { throw failure }
        catch (_: Throwable) {}
        finally { callback.dispose() }
    }
    Unit
}
