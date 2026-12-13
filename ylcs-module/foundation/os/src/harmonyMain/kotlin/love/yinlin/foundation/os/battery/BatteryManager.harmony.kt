package love.yinlin.foundation.os.battery

import love.yinlin.coroutines.Coroutines
import love.yinlin.foundation.PlatformContext
import love.yinlin.platform.harmony.core.HarmonyBatteryInfo
import love.yinlin.platform.harmony.core.HarmonyBatteryInfo.PluggedType

actual object BatteryManager {
    actual suspend fun getBatteryInfo(context: PlatformContext): BatteryInfo = Coroutines.io {
        val power = when (HarmonyBatteryInfo.getPluggedType()) {
            PluggedType.None -> PowerSource.Battery
            PluggedType.AC -> PowerSource.AC
            PluggedType.USB -> PowerSource.USB
            PluggedType.Wireless -> PowerSource.Wireless
            PluggedType.Unknown -> null
        }
        BatteryInfo(level = BatteryLevel.fromPercentage(HarmonyBatteryInfo.getCapacity()), powerSource = power)
    }
}
