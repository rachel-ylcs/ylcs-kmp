@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.compose

import androidx.compose.foundation.gestures.Orientation
import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.compose.window.HarmonyWindowOrientation
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.ArkValue

internal class HarmonyNapiWindowOrientation(scope: HarmonyNapi, orientation: ArkValue) : HarmonyWindowOrientation, AutoCloseable {
    private val js = scope.runtime
    private val reference = scope.retain(orientation)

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

    override fun close() = reference.close()
}
