package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class DelegateSerializer<T, R> : KSerializer<T> {
    abstract val delegate: KSerializer<R>
    abstract fun encode(value: T): R
    abstract fun decode(value: R): T
    final override val descriptor: SerialDescriptor get() = delegate.descriptor
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeSerializableValue(delegate, encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeSerializableValue(delegate))
}
