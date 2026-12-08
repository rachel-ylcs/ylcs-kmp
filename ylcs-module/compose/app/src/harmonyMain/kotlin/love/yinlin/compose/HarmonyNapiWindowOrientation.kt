@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose

import androidx.compose.foundation.gestures.Orientation
import love.yinlin.compose.window.HarmonyWindowOrientation
import platform.harmony.napi.HarmonyNapi
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value

internal class HarmonyNapiWindowOrientation(env: napi_env, orientation: napi_value) : HarmonyWindowOrientation, AutoCloseable {
    private val js = HarmonyNapi(env)
    private val reference = js.retain(orientation)

    override val current: Orientation get() = js.withHandleScope {
        if (readInt(call(resolve(reference), "getOrientation")) == 2) Orientation.Horizontal else Orientation.Vertical
    }

    override fun set(orientation: Orientation?) {
        val mode = when (orientation) {
            Orientation.Vertical -> 1
            Orientation.Horizontal -> 2
            null -> 0
        }
        js.withHandleScope { call(resolve(reference), "setOrientation", number(mode)) }
    }

    override fun close() = js.release(reference)
}
