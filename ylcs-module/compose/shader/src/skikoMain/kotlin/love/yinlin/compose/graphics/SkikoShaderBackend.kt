package love.yinlin.compose.graphics

import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

internal class SkikoShaderBackend(private val effect: RuntimeEffect) : ShaderBackend {
    override fun brush(uniforms: List<ShaderUniform>): ShaderBuilder = SkikoShaderBuilder(effect, uniforms)
    override fun layerEffect(inputName: String): ShaderLayerEffect = SkikoShaderLayerEffect(RuntimeShaderBuilder(effect), inputName)
}
