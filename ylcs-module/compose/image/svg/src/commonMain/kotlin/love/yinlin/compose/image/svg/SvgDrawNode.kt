package love.yinlin.compose.image.svg

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path

@Stable
internal class SvgDrawNode(
    val children: List<SvgDrawNode>,
    val shape: SvgDrawPath?,
    val clip: Path?,
    val layer: Paint?,
    val text: SvgDrawText? = null,
)
