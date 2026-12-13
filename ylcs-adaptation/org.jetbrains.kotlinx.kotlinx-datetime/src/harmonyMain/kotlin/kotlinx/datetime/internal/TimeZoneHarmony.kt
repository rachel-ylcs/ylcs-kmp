package kotlinx.datetime.internal

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import love.yinlin.platform.harmony.core.HarmonyTimeService

private val tzdb = runCatching {
    TzdbOpenHarmony(listOf(Path.fromString("/system/etc/zoneinfo/tzdata"))).also {
        check(it.availableTimeZoneIds().isNotEmpty()) { "The OpenHarmony time zone database is empty or missing" }
    }
}

internal actual fun timeZoneById(zoneId: String): TimeZone = RegionTimeZone(tzdb.getOrThrow().rulesForId(zoneId), zoneId)

internal actual fun getAvailableZoneIds(): Set<String> = tzdb.getOrThrow().availableTimeZoneIds()

internal actual fun currentSystemDefaultZone(): Pair<String, TimeZone?> = try {
    HarmonyTimeService.systemTimeZoneId() to null
}
catch (failure: IllegalStateException) {
    throw IllegalTimeZoneException(failure.message ?: "Unable to obtain the OpenHarmony system time zone", failure)
}
