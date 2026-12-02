package love.yinlin.compose.graphics

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush

class ShaderSizeBrush(private val builder: ShaderBuilder) : ShaderBrush() {
    override fun createShader(size: Size): Shader = builder.build(size)
}
