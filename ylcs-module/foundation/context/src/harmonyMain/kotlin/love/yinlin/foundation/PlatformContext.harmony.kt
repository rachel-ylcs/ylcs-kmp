package love.yinlin.foundation

import love.yinlin.platform.harmony.napi.ArkReference
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi

actual class PlatformContext(private val reference: ArkReference) {
    fun <T> withContext(block: HarmonyNapi.(ArkValue) -> T): T = reference.withValue(block)
}
