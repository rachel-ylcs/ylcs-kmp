package love.yinlin.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.catchingNull
import kotlin.time.Instant

@PublishedApi
internal val DefaultTimeZone by lazy { catchingDefault(TimeZone.UTC) { TimeZone.currentSystemDefault() } }

@PublishedApi
internal val DefaultTime by lazy { LocalTime(0, 0, 0) }

inline val Instant.toLocalDateTime: LocalDateTime? get() = catchingNull { this.toLocalDateTime(DefaultTimeZone) }

inline val Long.toLocalDateTime: LocalDateTime? get() = Instant.fromEpochMilliseconds(this).toLocalDateTime

inline val LocalDate.toLocalDateTime: LocalDateTime get() = LocalDateTime(this, DefaultTime)

inline val Instant.toLocalDate: LocalDate? get() = this.toLocalDateTime?.date

inline val Long.toLocalDate: LocalDate? get() = this.toLocalDateTime?.date

inline val Instant.toLocalTime: LocalTime? get() = this.toLocalDateTime?.time

inline val Long.toLocalTime: LocalTime? get() = this.toLocalDateTime?.time

inline val LocalDateTime.toInstant: Instant get() = this.toInstant(DefaultTimeZone)

inline val LocalDateTime.toLong: Long get() = this.toInstant.toEpochMilliseconds()

inline val LocalDate.toInstant: Instant get() = this.toLocalDateTime.toInstant

inline val LocalDate.toLong: Long get() = this.toInstant.toEpochMilliseconds()
