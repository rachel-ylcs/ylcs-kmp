package love.yinlin.compose.graphics

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.skiaImageFilter
import androidx.compose.ui.graphics.skiaShader
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeShaderBuilder

internal class SkikoShaderLayerEffect(
    private val builder: RuntimeShaderBuilder,
    private val inputName: String,
) : ShaderLayerEffect {
    override fun float(name: String, value: Float) = builder.uniform(name, value)

    override fun color(name: String, value: Color) {
        val srgb = Color(value.toArgb())
        builder.uniform(name, srgb.red, srgb.green, srgb.blue, srgb.alpha)
    }

    override fun shader(name: String, value: Shader) = builder.child(name, value.skiaShader)

    override fun applyTo(input: RenderEffect): RenderEffect = ImageFilter.makeRuntimeShader(builder, inputName, input.skiaImageFilter).asComposeRenderEffect()

    override fun close() = builder.close()
}
