package love.yinlin.serialization.custom

import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.StringSerializer

@OptIn(CompatibleRachelApi::class)
object TimeZoneSerializer : StringSerializer<TimeZone>(metaClassName<TimeZone>()) {
    override fun encode(value: TimeZone): String = value.id
    override fun decode(value: String): TimeZone = TimeZoneContext.System.get(value)
}
