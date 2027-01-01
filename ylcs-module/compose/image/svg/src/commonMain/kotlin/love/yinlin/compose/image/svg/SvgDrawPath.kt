package love.yinlin.compose.image.svg

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke

@Stable
internal class SvgDrawPath(
    val path: Path,
    val matrix: Matrix?,
    val fill: Brush?,
    val fillOpacity: Float,
    val stroke: Brush?,
    val strokeOpacity: Float,
    val strokeStyle: Stroke?,
)
