package love.yinlin.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

abstract class MapDelegateSerializer<T, K, V>(keySerializer: KSerializer<K>, valueSerializer: KSerializer<V>) : KSerializer<T> {
    abstract fun encode(value: T): Map<K, V>
    abstract fun decode(value: Map<K, V>): T

    private val delegate = MapSerializer(keySerializer, valueSerializer)
    final override val descriptor: SerialDescriptor = delegate.descriptor
    final override fun serialize(encoder: Encoder, value: T) = encoder.encodeSerializableValue(delegate, encode(value))
    final override fun deserialize(decoder: Decoder): T = decode(decoder.decodeSerializableValue(delegate))
}
