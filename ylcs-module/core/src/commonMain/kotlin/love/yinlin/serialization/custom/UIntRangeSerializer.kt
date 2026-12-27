package love.yinlin.serialization.custom

import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.bit.pack
import love.yinlin.bit.unpack
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.LongSerializer

@OptIn(CompatibleRachelApi::class)
object UIntRangeSerializer : LongSerializer<UIntRange>(metaClassName<UIntRange>()) {
    override fun encode(value: UIntRange): Long = value.first.pack(value.last)
    override fun decode(value: Long): UIntRange = value.unpack { first: UInt, last: UInt -> UIntRange(first, last) }
}
