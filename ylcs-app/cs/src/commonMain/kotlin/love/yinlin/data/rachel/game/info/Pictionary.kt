package love.yinlin.data.rachel.game.info

import androidx.compose.runtime.Stable
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure
import love.yinlin.data.rachel.game.RankConfig
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import kotlin.io.encoding.Base64

@Stable
@Serializable(PaintPath.Serializer::class)
@SerialName("PP")
data class PaintPath(
    @SerialName("p") val paths: List<Long>,
    @SerialName("w") val width: Float,
    @SerialName("c") val color: Int
) {
    object Serializer : KSerializer<PaintPath> {
        override val descriptor: SerialDescriptor = buildClassSerialDescriptor("PP") {
            element<String>("p")
            element<Float>("w")
            element<Int>("c")
        }

        override fun serialize(encoder: Encoder, value: PaintPath) {
            encoder.encodeStructure(descriptor) {
                val bytes = ByteArrayIO(value.paths.size * Long.SIZE_BYTES).write {
                    value.paths.forEachIndexed { index, path ->
                        writeLong(index * Long.SIZE_BYTES, path, Endian.BIG)
                    }
                }
                encodeStringElement(descriptor, 0, Base64.encode(bytes))
                encodeFloatElement(descriptor, 1, value.width)
                encodeIntElement(descriptor, 2, value.color)
            }
        }

        override fun deserialize(decoder: Decoder): PaintPath = decoder.decodeStructure(descriptor) {
            val paths: MutableList<Long> = []
            var width = 1f
            var color = 0
            while (true) {
                when (val index = decodeElementIndex(descriptor)) {
                    0 -> {
                        val base64Str = decodeStringElement(descriptor, 0)
                        val io = ByteArrayIO(Base64.decode(base64Str))
                        repeat(io.size / Long.SIZE_BYTES) { index ->
                            paths += io.readLong(index * Long.SIZE_BYTES, Endian.BIG)
                        }
                    }
                    1 -> width = decodeFloatElement(descriptor, 1)
                    2 -> color = decodeIntElement(descriptor, 2)
                    CompositeDecoder.DECODE_DONE -> break
                    else -> error("unexpected index: $index")
                }
            }
            PaintPath(paths, width, color)
        }
    }
}

@Stable
@Suppress("MayBeConstant")
data object PConfig : RankConfig() {
    val minAnswerLength: Int = 1 // 最小答案长度
    val maxAnswerLength: Int = 12 // 最大答案长度
}

@Stable
@Serializable
data class PictionaryQuestion(
    val paths: List<PaintPath>,
    val count: Int
)
