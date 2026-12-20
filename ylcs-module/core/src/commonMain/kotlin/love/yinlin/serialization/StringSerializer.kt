package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class StringSerializer<T>(name: String) : KSerializer<T> {
    abstract fun encode(value: T): String
    abstract fun decode(value: String): T

    final override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("json.convert.$name", PrimitiveKind.STRING)
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeString())
}
