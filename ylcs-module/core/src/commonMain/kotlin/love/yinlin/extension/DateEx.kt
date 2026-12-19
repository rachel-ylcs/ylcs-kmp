package love.yinlin.extension

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.format.char
import love.yinlin.exception.catchingNull
import love.yinlin.time.toLocalDateTime
import kotlin.jvm.JvmInline
import kotlin.time.Clock

object DateEx {
    @JvmInline
    value class Formatter<T>(private val factory: DateTimeFormat<T>) {
        fun parse(input: CharSequence): T? = factory.parseOrNull(input)
        fun format(value: T): String? = catchingNull { factory.format(value) }

        companion object {
            val standardDateTime = Formatter(LocalDateTime.Format {
                year()
                char('-')
                monthNumber()
                char('-')
                day()
                char(' ')
                hour()
                char(':')
                minute()
                char(':')
                second()
            })

            val standardDate = Formatter(LocalDate.Format {
                year()
                char('-')
                monthNumber()
                char('-')
                day()
            })

            val standardTime = Formatter(LocalTime.Format {
                hour()
                char(':')
                minute()
                char(':')
                second()
            })
        }
    }

    val Current: LocalDateTime get() = Clock.System.now().toLocalDateTime!!

    val CurrentString: String get() = Formatter.standardDateTime.format(Current)!!

    val Today: LocalDate get() = Current.date

    val TodayLong: Long get() = Today.toEpochDays()

    val TodayString: String get() = Formatter.standardDate.format(Today)!!
}
