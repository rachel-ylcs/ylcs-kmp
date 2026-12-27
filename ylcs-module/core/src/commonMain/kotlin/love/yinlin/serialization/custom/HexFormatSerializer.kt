package love.yinlin.serialization.custom

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName

@OptIn(ExperimentalSerializationApi::class, CompatibleRachelApi::class)
object HexFormatSerializer : KSerializer<HexFormat> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor(metaClassName<HexFormat>()) {
        element<Boolean>("upperCase", isOptional = true)
        element("bytes", BytesSerializer.descriptor, isOptional = true)
        element("number", NumberSerializer.descriptor, isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: HexFormat) = encoder.encodeStructure(descriptor) {
        if (value.upperCase != HexFormat.Default.upperCase || shouldEncodeElementDefault(descriptor, 0)) {
            encodeBooleanElement(descriptor, 0, value.upperCase)
        }
        if (!BytesSerializer.isDefault(value.bytes) || shouldEncodeElementDefault(descriptor, 1)) {
            encodeSerializableElement(descriptor, 1, BytesSerializer, value.bytes)
        }
        if (!NumberSerializer.isDefault(value.number) || shouldEncodeElementDefault(descriptor, 2)) {
            encodeSerializableElement(descriptor, 2, NumberSerializer, value.number)
        }
    }

    override fun deserialize(decoder: Decoder): HexFormat = decoder.decodeStructure(descriptor) {
        val composite = this
        HexFormat {
            composite.decodeFields(descriptor) { index ->
                when (index) {
                    0 -> upperCase = composite.decodeBooleanElement(descriptor, 0)
                    1 -> {
                        val value = composite.decodeSerializableElement(descriptor, 1, BytesSerializer)
                        bytes {
                            bytesPerLine = value.bytesPerLine
                            bytesPerGroup = value.bytesPerGroup
                            groupSeparator = value.groupSeparator
                            byteSeparator = value.byteSeparator
                            bytePrefix = value.bytePrefix
                            byteSuffix = value.byteSuffix
                        }
                    }
                    2 -> {
                        val value = composite.decodeSerializableElement(descriptor, 2, NumberSerializer)
                        number {
                            prefix = value.prefix
                            suffix = value.suffix
                            removeLeadingZeros = value.removeLeadingZeros
                            minLength = value.minLength
                        }
                    }
                    else -> throw SerializationException("Unexpected HexFormat field index $index")
                }
            }
        }
    }

    private object BytesSerializer : KSerializer<HexFormat.BytesHexFormat> {
        private val defaults = HexFormat.Default.bytes

        override val descriptor: SerialDescriptor = buildClassSerialDescriptor("kotlin.text.HexFormat.BytesHexFormat") {
            element<Int>("bytesPerLine", isOptional = true)
            element<Int>("bytesPerGroup", isOptional = true)
            element<String>("groupSeparator", isOptional = true)
            element<String>("byteSeparator", isOptional = true)
            element<String>("bytePrefix", isOptional = true)
            element<String>("byteSuffix", isOptional = true)
        }

        fun isDefault(value: HexFormat.BytesHexFormat): Boolean =
            value.bytesPerLine == defaults.bytesPerLine &&
                value.bytesPerGroup == defaults.bytesPerGroup &&
                value.groupSeparator == defaults.groupSeparator &&
                value.byteSeparator == defaults.byteSeparator &&
                value.bytePrefix == defaults.bytePrefix &&
                value.byteSuffix == defaults.byteSuffix

        override fun serialize(encoder: Encoder, value: HexFormat.BytesHexFormat) = encoder.encodeStructure(descriptor) {
            if (value.bytesPerLine != defaults.bytesPerLine || shouldEncodeElementDefault(descriptor, 0)) {
                encodeIntElement(descriptor, 0, value.bytesPerLine)
            }
            if (value.bytesPerGroup != defaults.bytesPerGroup || shouldEncodeElementDefault(descriptor, 1)) {
                encodeIntElement(descriptor, 1, value.bytesPerGroup)
            }
            if (value.groupSeparator != defaults.groupSeparator || shouldEncodeElementDefault(descriptor, 2)) {
                encodeStringElement(descriptor, 2, value.groupSeparator)
            }
            if (value.byteSeparator != defaults.byteSeparator || shouldEncodeElementDefault(descriptor, 3)) {
                encodeStringElement(descriptor, 3, value.byteSeparator)
            }
            if (value.bytePrefix != defaults.bytePrefix || shouldEncodeElementDefault(descriptor, 4)) {
                encodeStringElement(descriptor, 4, value.bytePrefix)
            }
            if (value.byteSuffix != defaults.byteSuffix || shouldEncodeElementDefault(descriptor, 5)) {
                encodeStringElement(descriptor, 5, value.byteSuffix)
            }
        }

        override fun deserialize(decoder: Decoder): HexFormat.BytesHexFormat = decoder.decodeStructure(descriptor) {
            val composite = this
            HexFormat {
                bytes {
                    composite.decodeFields(descriptor) { index ->
                        when (index) {
                            0 -> bytesPerLine = composite.decodeIntElement(descriptor, 0)
                            1 -> bytesPerGroup = composite.decodeIntElement(descriptor, 1)
                            2 -> groupSeparator = composite.decodeStringElement(descriptor, 2)
                            3 -> byteSeparator = composite.decodeStringElement(descriptor, 3)
                            4 -> bytePrefix = composite.decodeStringElement(descriptor, 4)
                            5 -> byteSuffix = composite.decodeStringElement(descriptor, 5)
                            else -> throw SerializationException("Unexpected HexFormat.bytes field index $index")
                        }
                    }
                }
            }.bytes
        }
    }

    private object NumberSerializer : KSerializer<HexFormat.NumberHexFormat> {
        private val defaults = HexFormat.Default.number

        override val descriptor: SerialDescriptor = buildClassSerialDescriptor("kotlin.text.HexFormat.NumberHexFormat") {
            element<String>("prefix", isOptional = true)
            element<String>("suffix", isOptional = true)
            element<Boolean>("removeLeadingZeros", isOptional = true)
            element<Int>("minLength", isOptional = true)
        }

        fun isDefault(value: HexFormat.NumberHexFormat): Boolean =
            value.prefix == defaults.prefix &&
                value.suffix == defaults.suffix &&
                value.removeLeadingZeros == defaults.removeLeadingZeros &&
                value.minLength == defaults.minLength

        override fun serialize(encoder: Encoder, value: HexFormat.NumberHexFormat) = encoder.encodeStructure(descriptor) {
            if (value.prefix != defaults.prefix || shouldEncodeElementDefault(descriptor, 0)) {
                encodeStringElement(descriptor, 0, value.prefix)
            }
            if (value.suffix != defaults.suffix || shouldEncodeElementDefault(descriptor, 1)) {
                encodeStringElement(descriptor, 1, value.suffix)
            }
            if (value.removeLeadingZeros != defaults.removeLeadingZeros || shouldEncodeElementDefault(descriptor, 2)) {
                encodeBooleanElement(descriptor, 2, value.removeLeadingZeros)
            }
            if (value.minLength != defaults.minLength || shouldEncodeElementDefault(descriptor, 3)) {
                encodeIntElement(descriptor, 3, value.minLength)
            }
        }

        override fun deserialize(decoder: Decoder): HexFormat.NumberHexFormat = decoder.decodeStructure(descriptor) {
            val composite = this
            HexFormat {
                number {
                    composite.decodeFields(descriptor) { index ->
                        when (index) {
                            0 -> prefix = composite.decodeStringElement(descriptor, 0)
                            1 -> suffix = composite.decodeStringElement(descriptor, 1)
                            2 -> removeLeadingZeros = composite.decodeBooleanElement(descriptor, 2)
                            3 -> minLength = composite.decodeIntElement(descriptor, 3)
                            else -> throw SerializationException("Unexpected HexFormat.number field index $index")
                        }
                    }
                }
            }.number
        }
    }

    private inline fun CompositeDecoder.decodeFields(descriptor: SerialDescriptor, read: (Int) -> Unit) {
        if (decodeSequentially()) {
            for (index in 0 ..< descriptor.elementsCount) read(index)
        }
        else {
            while (true) {
                val index = decodeElementIndex(descriptor)
                if (index == CompositeDecoder.DECODE_DONE) break
                read(index)
            }
        }
    }
}
