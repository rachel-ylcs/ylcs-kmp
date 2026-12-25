package love.yinlin.compose.image.core

import android.graphics.drawable.AnimatedImageDrawable

interface AndroidRasterFrames : RasterFrames {
    fun takeDrawable(): AnimatedImageDrawable?
}
