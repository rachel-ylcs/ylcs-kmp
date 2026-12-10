package love.yinlin.platform.harmony.arkts

import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi

fun HarmonyNapi.loadArkExports(source: ArkModuleSource): ArkValue = when (source) {
    is ArkModuleSource.System -> module(source.name)
    is ArkModuleSource.Application -> module(source.path, source.moduleInfo)
}
