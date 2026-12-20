package kotlinx.datetime.internal

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneDatabase
import kotlinx.datetime.TimeZoneIdProvider
import love.yinlin.platform.harmony.core.HarmonyTimeService

internal actual val timeZoneDatabaseImpl: TimeZoneDatabase = tryInitializeTimezoneDatabase {
    TzdbOpenHarmony(["/system/etc/zoneinfo/tzdata"]).also {
        check(it.availableZoneIds().isNotEmpty()) { "The OpenHarmony time zone database is empty or missing" }
    }
}

internal actual val systemTimeZoneIdProvider: TimeZoneIdProvider = object : TimeZoneIdProvider {
    override fun currentTimeZoneId(): String = try {
        HarmonyTimeService.timeZone
    }
    catch (failure: IllegalStateException) {
        throw IllegalTimeZoneException(failure.message ?: "Unable to obtain the OpenHarmony system time zone", failure)
    }
}

internal actual fun currentSystemDefaultTimeZone(): TimeZone =
    systemTimezoneDatabase.get(systemTimeZoneIdProvider.currentTimeZoneId())
