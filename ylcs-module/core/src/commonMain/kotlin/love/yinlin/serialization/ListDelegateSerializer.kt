package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class ListDelegateSerializer<T, E>(elementSerializer: KSerializer<E>) : KSerializer<T> {
    abstract fun encode(value: T): List<E>
    abstract fun decode(value: List<E>): T

    private val delegate = ListSerializer(elementSerializer)
    final override val descriptor: SerialDescriptor = delegate.descriptor
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeSerializableValue(delegate, encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeSerializableValue(delegate))
}
