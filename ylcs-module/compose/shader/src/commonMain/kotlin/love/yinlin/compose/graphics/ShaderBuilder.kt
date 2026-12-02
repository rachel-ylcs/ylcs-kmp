package love.yinlin.compose.graphics

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader

fun interface ShaderBuilder {
    fun build(size: Size): Shader
}
