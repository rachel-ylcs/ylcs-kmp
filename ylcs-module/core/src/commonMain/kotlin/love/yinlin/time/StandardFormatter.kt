package love.yinlin.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.format.char
import love.yinlin.exception.catchingNull
import kotlin.jvm.JvmInline

@JvmInline
value class StandardFormatter<T : Any>(private val factory: DateTimeFormat<T>) : Formatter<T> {
    override fun parse(value: CharSequence): T? = factory.parseOrNull(value)
    override fun format(value: T): String? = catchingNull { factory.format(value) }

    companion {
        val DateTime = StandardFormatter(LocalDateTime.Format {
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

        val Date = StandardFormatter(LocalDate.Format {
            year()
            char('-')
            monthNumber()
            char('-')
            day()
        })

        val Time = StandardFormatter(LocalTime.Format {
            hour()
            char(':')
            minute()
            char(':')
            second()
        })
    }
}
