package kotlinx.datetime.internal

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toKString
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import platform.harmony.time.OH_TimeService_GetTimeZone
import platform.harmony.time.TIMESERVICE_ERR_OK

private val tzdb = runCatching {
    TzdbOpenHarmony(listOf(Path.fromString("/system/etc/zoneinfo/tzdata"))).also {
        check(it.availableTimeZoneIds().isNotEmpty()) { "The OpenHarmony time zone database is empty or missing" }
    }
}

internal actual fun timeZoneById(zoneId: String): TimeZone =
    RegionTimeZone(tzdb.getOrThrow().rulesForId(zoneId), zoneId)

internal actual fun getAvailableZoneIds(): Set<String> =
    tzdb.getOrThrow().availableTimeZoneIds()

@OptIn(ExperimentalForeignApi::class)
internal actual fun currentSystemDefaultZone(): Pair<String, TimeZone?> = memScoped {
    val capacity = 256
    val buffer = allocArray<ByteVar>(capacity)
    val result = OH_TimeService_GetTimeZone(buffer, capacity.toUInt())
    if (result != TIMESERVICE_ERR_OK) throw IllegalTimeZoneException("Unable to obtain the OpenHarmony system time zone: $result")
    buffer.toKString() to null
}
