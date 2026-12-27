package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class ByteSerializer<T>(name: String) : KSerializer<T> {
    abstract fun encode(value: T): Byte
    abstract fun decode(value: Byte): T

    final override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("standard.$name", PrimitiveKind.BYTE)
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeByte(encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeByte())
}
