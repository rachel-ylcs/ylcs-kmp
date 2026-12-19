package love.yinlin.compose.ui.widget

import love.yinlin.collection.remove
import love.yinlin.exception.throwSuppressed
import love.yinlin.platform.harmony.napi.ArkReference
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi

private val scanKits = mutableListOf<ArkReference>()

fun installHarmonyQrcodeScanner(scope: HarmonyNapi, exports: ArkValue) = with(scope) {
    export(exports, "bindQrcodeScanKit", 1) { args ->
        val previous = scanKits.firstOrNull { runtime.isSameEnvironment(it.runtime) }
        val current = retain(args[0])
        throwSuppressed({
            if (previous == null) {
                val environment = runtime
                environment.onClose { scanKits.remove { environment.isSameEnvironment(it.runtime) } }
            }
            else {
                previous.close()
                scanKits.remove(previous)
            }
            scanKits.add(current)
        }, current::close)
        null
    }
}

internal fun HarmonyNapi.scanKit(): ArkValue = resolve(checkNotNull(scanKits.firstOrNull { runtime.isSameEnvironment(it.runtime) }))
