package love.yinlin.compose.image.svg

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.ImageRender
import love.yinlin.compose.image.core.ImageRenderContext
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.parser.svg.Svg as SvgParser
import love.yinlin.foundation.parser.xml.Xml
import love.yinlin.foundation.parser.xml.XmlEvent

/** A single static SVG image rendered from the framework's parsed document. */
object SvgImageFormat : ImageFormat {
    override val cache: ImageCache = object : ImageCache {
        override fun store(data: ImageData): ImageData = data
        override fun canReuse(data: ImageData, required: () -> ImageSize): Boolean = true
    }

    override val renderer: ImageRender = object : ImageRender {
        @Composable
        override fun render(data: ImageData, context: ImageRenderContext) {
            val painter = rememberSvgImagePainter(data as SvgImageData)
            Image(
                painter = painter,
                contentDescription = context.contentDescription,
                modifier = context.modifier,
                alignment = context.alignment,
                contentScale = context.contentScale,
                alpha = context.alpha,
                colorFilter = context.options.colorFilter,
            )
        }
    }

    override suspend fun detect(probe: ImageProbe): Boolean {
        if (probe.source.inputs.size != 1) return false
        val header = probe.readPrefix(0, 32)?.decodeToString() ?: return false
        val start = header.removePrefix("\uFEFF").firstOrNull { it != ' ' && it != '\t' && it != '\r' && it != '\n' }
        if (start != null && start != '<') return false
        val previewSize = 4096
        val prefix = probe.readPrefix(0, previewSize) ?: return false
        val preview = readRoot(prefix)
        val root = preview ?: if (prefix.size < previewSize) return false
        else probe.input(0).readByteArray()?.let(::readRoot) ?: return false
        return root.name.localName == "svg" && (root.name.namespaceUri == null || root.name.namespaceUri == "http://www.w3.org/2000/svg")
    }

    private fun readRoot(bytes: ByteArray): XmlEvent.StartElement? =
        catchingNull { Xml.Default.reader(bytes).next() } as? XmlEvent.StartElement

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val bytes = requireNotNull(request.input(0).readByteArray()) { "SVG decoding requires encoded bytes" }
        require(bytes.size in 1 .. request.maxSourceBytes) { "SVG image is empty or exceeds the byte budget" }
        SvgDrawing(SvgParser.parse(bytes)).build(bytes.size)
    }
}
