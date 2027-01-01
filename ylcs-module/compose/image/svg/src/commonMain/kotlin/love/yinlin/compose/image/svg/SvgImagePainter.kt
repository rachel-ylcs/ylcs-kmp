package love.yinlin.compose.image.svg

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.rememberTextMeasurer

@Composable
internal fun rememberSvgImagePainter(data: SvgImageData): Painter {
    val textMeasurer = rememberTextMeasurer()
    return remember(data, textMeasurer) { SvgPainter(data, textMeasurer) }
}
