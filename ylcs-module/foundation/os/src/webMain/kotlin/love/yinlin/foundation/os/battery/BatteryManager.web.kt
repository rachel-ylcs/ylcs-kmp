@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.os.battery

import kotlinx.coroutines.await
import love.yinlin.exception.catchingDefault
import love.yinlin.foundation.PlatformContext
import love.yinlin.web.browser.Browser
import love.yinlin.web.browser.requestBattery
import kotlin.time.Duration.Companion.seconds

actual object BatteryManager {
    actual suspend fun getBatteryInfo(context: PlatformContext): BatteryInfo = catchingDefault(BatteryInfo()) {
        val request = Browser.navigator?.requestBattery() ?: return@catchingDefault BatteryInfo(level = BatteryLevel.Unsupported)

        val battery = request.await()
        val charging = battery.charging
        val fraction = battery.level
        val remaining = battery.dischargingTime.takeIf { !charging && it.isFinite() && it >= 0.0 }?.seconds

        BatteryInfo(
            level = BatteryLevel.fromFraction(fraction),
            chargingState = when {
                !charging -> BatteryChargingState.Discharging
                fraction == 1.0 || fraction !in 0.0 .. 1.0 -> null
                else -> BatteryChargingState.Charging
            },
            remainingTime = remaining
        )
    }
}
