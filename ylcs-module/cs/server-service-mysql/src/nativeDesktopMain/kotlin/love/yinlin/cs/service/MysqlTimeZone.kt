package love.yinlin.cs.service

import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.serialization.Serializable
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.serialization.StringSerializer
import love.yinlin.reflect.metaClassName
import love.yinlin.time.Clock

@Serializable(MysqlTimeZone.Serializer::class)
inline value class MysqlTimeZone(val value: TimeZone) {
    companion {
        val UTC = MysqlTimeZone(TimeZone.UTC)
        val Default = MysqlTimeZone(TimeZoneContext.System.get("Asia/Shanghai"))

        // MySQL 时区格式：±HH:MM
        private fun formatOffset(totalMinutes: Int): String {
            val sign = if (totalMinutes < 0) '-' else '+'
            val absMinutes = if (totalMinutes < 0) -totalMinutes else totalMinutes
            return "$sign${(absMinutes / 60).toString().padStart(2, '0')}:${(absMinutes % 60).toString().padStart(2, '0')}"
        }
    }

    private val offset: String get() = formatOffset(value.offsetAt(Clock.CurrentInstant).totalSeconds / 60)

    val urlEncoded: String get() = offset.replace("+", "%2B").replace(":", "%3A")

    override fun toString(): String = offset

    @OptIn(CompatibleRachelApi::class)
    object Serializer : StringSerializer<MysqlTimeZone>(metaClassName<MysqlTimeZone>()) {
        private val OffsetRegex = Regex("""^([+-]?)(\d{1,2})(?::?(\d{2}))?$""")

        override fun encode(value: MysqlTimeZone): String = value.toString()
        override fun decode(value: String): MysqlTimeZone {
            val normalized = value.trim()
            if (normalized.isEmpty()) return Default

            if (normalized.equals("Z", true) || normalized.equals("UTC", true) || normalized.equals("GMT", true)) return UTC
            if (normalized.equals("SYSTEM", true)) return Default

            val result = OffsetRegex.matchEntire(normalized)
            if (result != null) {
                val [sign, hourText, minuteText] = result.destructured
                val minutes = hourText.toInt() * 60 + minuteText.ifEmpty { "0" }.toInt()
                val totalMinutes = if (sign == "-") -minutes else minutes
                return if (totalMinutes !in -839 .. 840) Default else MysqlTimeZone(TimeZoneContext.System.get(formatOffset(totalMinutes)))
            }

            return MysqlTimeZone(TimeZoneContext.System.get(normalized))
        }
    }
}
