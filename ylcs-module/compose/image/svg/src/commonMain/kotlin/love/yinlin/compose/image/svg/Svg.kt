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
import love.yinlin.foundation.parser.svg.Svg as SvgParser

/** A single static SVG image rendered from the framework's parsed document. */
object Svg : ImageFormat {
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
        SvgParser.probeRoot(prefix)?.let { return it }
        if (prefix.size < previewSize) return false
        val bytes = probe.input(0).readByteArray() ?: return false
        return SvgParser.probeRoot(bytes) == true
    }

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val bytes = requireNotNull(request.input(0).readByteArray()) { "SVG decoding requires encoded bytes" }
        require(bytes.size in 1 .. request.maxSourceBytes) { "SVG image is empty or exceeds the byte budget" }
        SvgDrawing(SvgParser.parse(bytes)).build(bytes.size)
    }
}
