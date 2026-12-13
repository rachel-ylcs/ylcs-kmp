package love.yinlin.foundation.os.system

import love.yinlin.platform.harmony.core.HarmonyDeviceInfo

actual object SystemManager {
    actual suspend fun getSystemVersion(): String? {
        val name = HarmonyDeviceInfo.getDistributionOSName().orEmpty()
        val version = HarmonyDeviceInfo.getDistributionOSVersion().orEmpty()
        if (name.isNotBlank() && version.isNotBlank()) return "$name $version"
        return HarmonyDeviceInfo.getOSFullName()?.takeIf { it.isNotBlank() }
    }

    actual suspend fun getUserName(): String? = null
}
