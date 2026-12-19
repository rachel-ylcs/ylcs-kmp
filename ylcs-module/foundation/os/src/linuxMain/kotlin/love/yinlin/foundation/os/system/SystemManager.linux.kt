package love.yinlin.foundation.os.system

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.pointed
import kotlinx.cinterop.toKString
import love.yinlin.exception.catchingNull
import platform.posix.geteuid
import platform.posix.getpwuid

@OptIn(ExperimentalForeignApi::class)
actual object SystemManager {
    actual suspend fun getSystemVersion(): String? = LinuxSystemReader.getSystemVersion()

    actual suspend fun getUserName(): String? = catchingNull { getpwuid(geteuid())?.pointed?.pw_name?.toKString()?.takeIf { it.isNotBlank() } }
}
