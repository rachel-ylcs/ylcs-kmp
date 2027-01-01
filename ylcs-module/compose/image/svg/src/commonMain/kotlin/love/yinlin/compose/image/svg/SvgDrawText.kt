package love.yinlin.compose.image.svg

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.text.TextStyle

@Stable
internal class SvgDrawText(
    val value: String,
    val origin: Offset,
    val matrix: Matrix,
    val style: TextStyle,
    val anchor: String?
)
