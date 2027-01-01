package love.yinlin.compose.image.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

@Stable
interface ImageRenderContext {
    val options: ImageOptions
    val isPlaying: Boolean
    val modifier: Modifier
    val contentDescription: String
    val alignment: Alignment
    val contentScale: ContentScale
    val alpha: Float

    @Composable
    fun Raster(data: ImageData)
}
