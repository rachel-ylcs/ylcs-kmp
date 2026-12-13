@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.harmony.systeminfo.*

object HarmonyDeviceInfo {
    fun getDistributionOSName(): String? = OH_GetDistributionOSName()?.toKString()

    fun getDistributionOSVersion(): String? = OH_GetDistributionOSVersion()?.toKString()

    fun getOSFullName(): String? = OH_GetOSFullName()?.toKString()
}
