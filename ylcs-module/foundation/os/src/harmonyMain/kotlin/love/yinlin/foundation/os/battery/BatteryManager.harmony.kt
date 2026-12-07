package love.yinlin.foundation.os.battery

import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.coroutines.Coroutines
import love.yinlin.foundation.PlatformContext
import platform.harmony.systeminfo.*

@OptIn(ExperimentalForeignApi::class)
actual object BatteryManager {
    actual suspend fun getBatteryInfo(context: PlatformContext): BatteryInfo = Coroutines.io {
        val power = when (OH_BatteryInfo_GetPluggedType()) {
            PLUGGED_TYPE_NONE -> PowerSource.Battery
            PLUGGED_TYPE_AC -> PowerSource.AC
            PLUGGED_TYPE_USB -> PowerSource.USB
            PLUGGED_TYPE_WIRELESS -> PowerSource.Wireless
            else -> null
        }
        BatteryInfo(level = BatteryLevel.fromPercentage(OH_BatteryInfo_GetCapacity()), powerSource = power)
    }
}
