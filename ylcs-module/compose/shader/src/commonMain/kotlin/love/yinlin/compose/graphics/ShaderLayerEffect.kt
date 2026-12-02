package love.yinlin.compose.graphics

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader

interface ShaderLayerEffect : AutoCloseable {
    fun float(name: String, value: Float)
    fun color(name: String, value: Color)
    fun shader(name: String, value: Shader)
    fun applyTo(input: RenderEffect): RenderEffect
}
