@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose.ui.widget

import kotlinx.cinterop.*
import platform.harmony.napi.*

private val scanKits = mutableMapOf<COpaquePointer, napi_ref>()

/** Installs the binding for the platform Scan Kit module in the application's native exports. */
@ExperimentalForeignApi
fun installHarmonyQrcodeScanner(env: napi_env, exports: napi_value) {
    val js = HarmonyNapi(env)
    js.put(exports, "bindQrcodeScanKit", js.value { napi_create_function(env, "bindQrcodeScanKit", 17UL, bindScanKit, null, it) })
}

internal fun HarmonyNapi.scanKit(): napi_value {
    val reference = checkNotNull(scanKits[env]) { "当前设备尚未接入 HarmonyOS Scan Kit" }
    return resolve(reference)
}

private val removeScanKit = staticCFunction { data: COpaquePointer? ->
    if (data != null) scanKits.remove(data)
    Unit
}

private val bindScanKit = staticCFunction { env: napi_env?, info: napi_callback_info? -> setScanKit(env, info) }

private fun setScanKit(env: napi_env?, info: napi_callback_info?): napi_value? = try {
    memScoped {
        val environment = checkNotNull(env)
        val js = HarmonyNapi(environment)
        val argument = alloc<napi_valueVar>()
        val count = alloc<ULongVar> { value = 1UL }
        js.checkStatus(napi_get_cb_info(env, info, count.ptr, argument.ptr, null, null))
        require(count.value == 1UL)
        val value = js.retain(checkNotNull(argument.value))
        val previous = scanKits[environment]
        try {
            if (previous == null) js.checkStatus(napi_add_env_cleanup_hook(env, removeScanKit, env))
            else js.release(previous)
            scanKits[environment] = value
        }
        catch (failure: Throwable) {
            napi_delete_reference(env, value)
            throw failure
        }
        null
    }
}
catch (failure: Throwable) {
    napi_throw_error(env, null, failure.message ?: "Could not bind Scan Kit")
    null
}
