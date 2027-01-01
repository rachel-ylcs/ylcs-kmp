package love.yinlin.compose.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import love.yinlin.compose.image.loader.ImageResult

internal expect object PlatformImage {
    @Composable
    fun hardwareAllowed(): Boolean

    @Composable
    fun rememberPlatformAnimatedPainter(result: ImageResult, state: ImageState): Painter?
}
