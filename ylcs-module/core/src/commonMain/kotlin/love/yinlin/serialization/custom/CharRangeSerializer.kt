package love.yinlin.serialization.custom

import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.bit.pack
import love.yinlin.bit.unpack
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.IntSerializer

@OptIn(CompatibleRachelApi::class)
object CharRangeSerializer : IntSerializer<CharRange>(metaClassName<CharRange>()) {
    override fun encode(value: CharRange): Int = value.first.pack(value.last)
    override fun decode(value: Int): CharRange = value.unpack { first: Char, last: Char -> CharRange(first, last) }
}
