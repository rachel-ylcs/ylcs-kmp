package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.napi_value

@OptIn(ExperimentalForeignApi::class)
class ArkValue internal constructor(
    internal val scope: HarmonyNapi,
    internal val handle: napi_value
)
