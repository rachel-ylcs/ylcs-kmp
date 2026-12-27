package love.yinlin.serialization.custom

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure
import kotlinx.serialization.serializer
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName

@OptIn(ExperimentalSerializationApi::class, CompatibleRachelApi::class)
object RegexSerializer : KSerializer<Regex> {
    private val optionsSerializer = SetSerializer(serializer<RegexOption>())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor(metaClassName<RegexOption>()) {
        element<String>("pattern")
        element("options", optionsSerializer.descriptor, isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: Regex) = encoder.encodeStructure(descriptor) {
        encodeStringElement(descriptor, 0, value.pattern)
        val options = value.options
        if (options.isNotEmpty() || shouldEncodeElementDefault(descriptor, 1)) {
            encodeSerializableElement(descriptor, 1, optionsSerializer, options)
        }
    }

    override fun deserialize(decoder: Decoder): Regex = decoder.decodeStructure(descriptor) {
        if (decodeSequentially()) {
            Regex(
                pattern = decodeStringElement(descriptor, 0),
                options = decodeSerializableElement(descriptor, 1, optionsSerializer),
            )
        }
        else {
            var pattern: String? = null
            var options: Set<RegexOption> = []

            while (true) {
                when (val index = decodeElementIndex(descriptor)) {
                    0 -> pattern = decodeStringElement(descriptor, 0)
                    1 -> options = decodeSerializableElement(descriptor, 1, optionsSerializer)
                    CompositeDecoder.DECODE_DONE -> break
                    else -> throw SerializationException("Unexpected Regex field index $index")
                }
            }

            Regex(
                pattern = pattern ?: throw MissingFieldException("pattern", descriptor.serialName),
                options = options
            )
        }
    }
}
