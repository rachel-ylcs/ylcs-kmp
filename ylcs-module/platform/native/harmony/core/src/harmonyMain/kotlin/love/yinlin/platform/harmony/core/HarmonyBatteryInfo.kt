@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.systeminfo.*

object HarmonyBatteryInfo {
    enum class PluggedType { None, AC, USB, Wireless, Unknown }

    fun getCapacity(): Int = OH_BatteryInfo_GetCapacity()

    fun getPluggedType(): PluggedType = when (OH_BatteryInfo_GetPluggedType()) {
        PLUGGED_TYPE_NONE -> PluggedType.None
        PLUGGED_TYPE_AC -> PluggedType.AC
        PLUGGED_TYPE_USB -> PluggedType.USB
        PLUGGED_TYPE_WIRELESS -> PluggedType.Wireless
        else -> PluggedType.Unknown
    }
}
