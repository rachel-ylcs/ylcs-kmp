package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.harmony.time.OH_TimeService_GetTimeZone
import platform.harmony.time.TIMESERVICE_ERR_OK

@OptIn(ExperimentalForeignApi::class)
object HarmonyTimeService {
    fun systemTimeZoneId(): String {
        val buffer = ByteArray(256)
        val status = buffer.usePinned { OH_TimeService_GetTimeZone(it.addressOf(0), buffer.size.toUInt()) }
        check(status == TIMESERVICE_ERR_OK) { "Unable to obtain the OpenHarmony system time zone: $status" }
        val length = buffer.indexOf(0)
        check(length >= 0) { "The OpenHarmony system time zone ID was not null-terminated" }
        return buffer.decodeToString(endIndex = length)
    }
}
