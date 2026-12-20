package love.yinlin.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.catchingNull
import kotlin.time.Instant

@PublishedApi
internal val DefaultTimeZone = catchingDefault(TimeZone.UTC) { TimeZoneContext.System.currentTimeZone() }

@PublishedApi
internal val DefaultTime = LocalTime(0, 0, 0)

inline val Instant.toLocalDateTime: LocalDateTime? get() = catchingNull { this.toLocalDateTime(DefaultTimeZone) }

inline val Long.toLocalDateTime: LocalDateTime? get() = Instant.fromEpochMilliseconds(this).toLocalDateTime

inline val LocalDate.toLocalDateTime: LocalDateTime get() = LocalDateTime(this, DefaultTime)

inline val Instant.toLocalDate: LocalDate? get() = this.toLocalDateTime?.date

inline val Long.toLocalDate: LocalDate? get() = this.toLocalDateTime?.date

inline val Instant.toLocalTime: LocalTime? get() = this.toLocalDateTime?.time

inline val Long.toLocalTime: LocalTime? get() = this.toLocalDateTime?.time

inline val LocalDateTime.toInstant: Instant get() = this.toInstant(DefaultTimeZone, TransitionHandler.USE_OFFSET_BEFORE)

inline val LocalDateTime.toLong: Long get() = this.toInstant.toEpochMilliseconds()

inline val LocalDate.toInstant: Instant get() = this.toLocalDateTime.toInstant

inline val LocalDate.toLong: Long get() = this.toInstant.toEpochMilliseconds()

inline val Clock.Current: LocalDateTime get() = CurrentInstant.toLocalDateTime!!

inline val Clock.CurrentString: String get() = StandardFormatter.DateTime.format(Current)!!

inline val Clock.Today: LocalDate get() = Current.date

inline val Clock.TodayInstant: Instant get() = Today.toInstant

inline val Clock.TodayLong: Long get() = Today.toLong

inline val Clock.TodayString: String get() = StandardFormatter.Date.format(Today)!!

inline val Clock.TodayNum: Long get() = Today.toEpochDays()
