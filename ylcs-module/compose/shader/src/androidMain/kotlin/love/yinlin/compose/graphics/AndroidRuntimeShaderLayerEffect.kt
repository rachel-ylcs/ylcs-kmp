package love.yinlin.compose.graphics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import android.graphics.RenderEffect as AndroidRenderEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.toArgb

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class AndroidRuntimeShaderLayerEffect(
    private val runtime: RuntimeShader,
    private val inputName: String,
) : ShaderLayerEffect {
    override fun float(name: String, value: Float) = runtime.setFloatUniform(name, value)
    override fun color(name: String, value: Color) = runtime.setColorUniform(name, value.toArgb())
    override fun shader(name: String, value: Shader) = runtime.setInputShader(name, value)

    override fun applyTo(input: RenderEffect): RenderEffect {
        val effect = AndroidRenderEffect.createRuntimeShaderEffect(runtime, inputName)
        return AndroidRenderEffect.createChainEffect(effect, input.asAndroidRenderEffect()).asComposeRenderEffect()
    }

    override fun close() = Unit
}
