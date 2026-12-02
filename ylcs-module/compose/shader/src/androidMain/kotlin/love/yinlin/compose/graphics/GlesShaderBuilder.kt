package love.yinlin.compose.graphics

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader

internal class GlesShaderBuilder(
    private val fragment: String,
    private val uniforms: List<ShaderUniform>,
) : ShaderBuilder {
    override fun build(size: Size): Shader = GlesShaderRenderer.render(fragment, uniforms, size)
}
