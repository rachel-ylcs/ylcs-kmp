package love.yinlin.compose.image.core

import androidx.compose.runtime.Composable

interface ImageRender {
    @Composable
    fun render(data: ImageData, context: ImageRenderContext)

    companion object {
        val Raster: ImageRender = object : ImageRender {
            @Composable
            override fun render(data: ImageData, context: ImageRenderContext) = context.raster(data)
        }
    }
}
