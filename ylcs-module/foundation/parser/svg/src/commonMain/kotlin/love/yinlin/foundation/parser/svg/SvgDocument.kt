package love.yinlin.foundation.parser.svg

import kotlinx.serialization.Serializable
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.StringSerializer

@Serializable(SvgDocument.Serializer::class)
class SvgDocument(
    val viewBox: SvgViewBox? = null,
    val width: SvgLength? = null,
    val height: SvgLength? = null,
    val preserveAspectRatio: String? = null,
    val root: SvgGroup = SvgGroup(),
) {
    val children: List<SvgElement> get() = root.children

    @OptIn(CompatibleRachelApi::class)
    object Serializer : StringSerializer<SvgDocument>(metaClassName<SvgDocument>()) {
        override fun encode(value: SvgDocument): String = Svg.encodeToString(value)
        override fun decode(value: String): SvgDocument = Svg.parse(value)
    }

    override fun equals(other: Any?): Boolean = other is SvgDocument &&
        viewBox == other.viewBox &&
        width == other.width &&
        height == other.height &&
        preserveAspectRatio == other.preserveAspectRatio &&
        root == other.root

    override fun hashCode(): Int {
        var result = viewBox?.hashCode() ?: 0
        result = 31 * result + (width?.hashCode() ?: 0)
        result = 31 * result + (height?.hashCode() ?: 0)
        result = 31 * result + (preserveAspectRatio?.hashCode() ?: 0)
        result = 31 * result + root.hashCode()
        return result
    }
}
