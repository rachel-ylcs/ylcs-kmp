package love.yinlin.serialization.custom

import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.bit.pack
import love.yinlin.bit.unpack
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.LongSerializer

@OptIn(CompatibleRachelApi::class)
object IntRangeSerializer : LongSerializer<IntRange>(metaClassName<IntRange>()) {
    override fun encode(value: IntRange): Long = value.first.pack(value.last)
    override fun decode(value: Long): IntRange = value.unpack { first: Int, last: Int -> IntRange(first, last) }
}
