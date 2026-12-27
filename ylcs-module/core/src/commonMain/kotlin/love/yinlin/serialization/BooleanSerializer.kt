package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class BooleanSerializer<T>(name: String) : KSerializer<T> {
    abstract fun encode(value: T): Boolean
    abstract fun decode(value: Boolean): T

    final override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("standard.$name", PrimitiveKind.BOOLEAN)
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeBoolean(encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeBoolean())
}
