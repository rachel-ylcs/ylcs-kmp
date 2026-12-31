package love.yinlin.compose.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import love.yinlin.compose.image.svg.SvgDrawing
import love.yinlin.compose.image.svg.rememberSvgImagePainter
import love.yinlin.foundation.parser.svg.Svg
import love.yinlin.foundation.parser.svg.SvgDocument

@Composable
fun rememberSvgPainter(svg: SvgDocument): Painter = rememberSvgImagePainter(remember(svg) { SvgDrawing(svg).build(0) })

/** Draws an in-memory SVG document synchronously. */
@Composable
fun Image(
    svg: SvgDocument,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
    androidx.compose.foundation.Image(
        painter = rememberSvgPainter(svg),
        contentDescription = null,
        modifier = modifier,
        alignment = alignment,
        contentScale = contentScale,
        alpha = alpha,
        colorFilter = colorFilter,
    )
}

/** Parses and draws SVG text synchronously. */
@Composable
fun Image(
    svg: String,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
    Image(remember(svg) { Svg.parse(svg) }, modifier, alignment, contentScale, alpha, colorFilter)
}
