package love.yinlin.foundation.os.system

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.harmony.systeminfo.OH_GetDistributionOSName
import platform.harmony.systeminfo.OH_GetDistributionOSVersion
import platform.harmony.systeminfo.OH_GetOSFullName

@OptIn(ExperimentalForeignApi::class)
actual object SystemManager {
    actual suspend fun getSystemVersion(): String? {
        val name = OH_GetDistributionOSName()?.toKString().orEmpty()
        val version = OH_GetDistributionOSVersion()?.toKString().orEmpty()
        if (name.isNotBlank() && version.isNotBlank()) return "$name $version"
        return OH_GetOSFullName()?.toKString()?.takeIf { it.isNotBlank() }
    }

    actual suspend fun getUserName(): String? = null
}
