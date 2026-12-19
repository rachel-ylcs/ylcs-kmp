package love.yinlin.time

import kotlin.time.Instant
import kotlin.time.Clock as KotlinClock

object Clock {
    val ZeroInstant: Instant = Instant.fromEpochMilliseconds(0L)

    inline val CurrentInstant: Instant get() = KotlinClock.System.now()

    inline val CurrentLong: Long get() = CurrentInstant.toEpochMilliseconds()

    fun uniqueId(id: Any? = null): String = "$CurrentLong$id"
}
