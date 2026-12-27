package love.yinlin.serialization.custom

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.PairSerializer
import kotlinx.serialization.builtins.serializer
import love.yinlin.serialization.DelegateSerializer

object ULongRangeSerializer : DelegateSerializer<ULongRange, Pair<ULong, ULong>>() {
    override val delegate: KSerializer<Pair<ULong, ULong>> = PairSerializer(ULong.serializer(), ULong.serializer())

    override fun encode(value: ULongRange): Pair<ULong, ULong> = value.first to value.last
    override fun decode(value: Pair<ULong, ULong>): ULongRange = ULongRange(value.first, value.second)
}
