package love.yinlin.serialization.custom

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.PairSerializer
import kotlinx.serialization.builtins.serializer
import love.yinlin.serialization.DelegateSerializer

object LongRangeSerializer : DelegateSerializer<LongRange, Pair<Long, Long>>() {
    override val delegate: KSerializer<Pair<Long, Long>> = PairSerializer(Long.serializer(), Long.serializer())

    override fun encode(value: LongRange): Pair<Long, Long> = value.first to value.last
    override fun decode(value: Pair<Long, Long>): LongRange = LongRange(value.first, value.second)
}
