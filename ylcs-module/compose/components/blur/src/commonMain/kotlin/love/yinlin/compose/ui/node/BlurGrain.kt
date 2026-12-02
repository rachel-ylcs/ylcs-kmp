package love.yinlin.compose.ui.node

import androidx.compose.ui.graphics.Shader

internal interface BlurGrain {
    fun shader(scale: Float): Shader
    fun release()
}
