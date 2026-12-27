package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class DoubleSerializer<T>(name: String) : KSerializer<T> {
    abstract fun encode(value: T): Double
    abstract fun decode(value: Double): T

    final override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("standard.$name", PrimitiveKind.DOUBLE)
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeDouble(encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeDouble())
}
