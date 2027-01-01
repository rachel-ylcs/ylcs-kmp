package love.yinlin.compose.image.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable

@Stable
interface ImageRender {
    @Composable
    fun Render(data: ImageData, context: ImageRenderContext)

    companion {
        @Stable
        val Raster: ImageRender = object : ImageRender {
            @Composable
            override fun Render(data: ImageData, context: ImageRenderContext) = context.Raster(data)
        }
    }
}
