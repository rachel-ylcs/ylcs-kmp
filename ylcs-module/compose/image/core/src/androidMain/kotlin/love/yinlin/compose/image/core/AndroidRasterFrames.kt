package love.yinlin.compose.image.core

import android.graphics.drawable.AnimatedImageDrawable
import androidx.compose.runtime.Stable

@Stable
interface AndroidRasterFrames : RasterFrames {
    fun takeDrawable(): AnimatedImageDrawable?
}
