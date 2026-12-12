package love.yinlin.cs.service

import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.serialization.Serializable
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.extension.DateEx
import love.yinlin.extension.StringSerializer
import love.yinlin.reflect.metaClassName

@Serializable(MysqlTimezone.Serializer::class)
value class MysqlTimezone(val value: TimeZone) {
    companion object {
        val UTC = MysqlTimezone(TimeZone.UTC)
        val Default = MysqlTimezone(TimeZone.of("Asia/Shanghai"))

        // MySQL 时区格式：±HH:MM
        private fun formatOffset(totalMinutes: Int): String {
            val sign = if (totalMinutes < 0) '-' else '+'
            val absMinutes = if (totalMinutes < 0) -totalMinutes else totalMinutes
            return "$sign${(absMinutes / 60).toString().padStart(2, '0')}:${(absMinutes % 60).toString().padStart(2, '0')}"
        }
    }

    private val offset: String get() {
        val totalSeconds = value.offsetAt(DateEx.CurrentInstant).totalSeconds
        val totalMinutes = (if (totalSeconds < 0) -totalSeconds else totalSeconds) / 60 * (if (totalSeconds < 0) -1 else 1)
        return formatOffset(totalMinutes)
    }

    val urlEncoded: String get() = offset.replace("+", "%2B").replace(":", "%3A")

    override fun toString(): String = offset

    @OptIn(CompatibleRachelApi::class)
    object Serializer : StringSerializer<MysqlTimezone>(metaClassName<MysqlTimezone>()) {
        private val OffsetRegex = Regex("""^([+-]?)(\d{1,2})(?::?(\d{2}))?$""")

        override fun encode(value: MysqlTimezone): String = value.toString()
        override fun decode(value: String): MysqlTimezone {
            val normalized = value.trim()
            if (normalized.isEmpty()) return Default

            if (normalized.equals("Z", true) || normalized.equals("UTC", true) || normalized.equals("GMT", true)) return UTC
            if (normalized.equals("SYSTEM", true)) return Default

            val result = OffsetRegex.matchEntire(normalized)
            if (result != null) {
                val [sign, hourText, minuteText] = result.destructured
                val minutes = hourText.toInt() * 60 + minuteText.ifEmpty { "0" }.toInt()
                val totalMinutes = if (sign == "-") -minutes else minutes
                return if (totalMinutes !in -839 .. 840) Default else MysqlTimezone(TimeZone.of(formatOffset(totalMinutes)))
            }

            return MysqlTimezone(TimeZone.of(normalized))
        }
    }
}
