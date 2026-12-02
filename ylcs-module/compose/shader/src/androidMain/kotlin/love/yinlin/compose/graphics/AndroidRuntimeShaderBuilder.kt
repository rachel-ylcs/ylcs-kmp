package love.yinlin.compose.graphics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader
import org.intellij.lang.annotations.Language

internal interface AndroidRuntimeShaderBuilder : ShaderBuilder {
    companion object {
        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        fun createAndroidShader(@Language("AGSL") source: String, uniforms: List<ShaderUniform>, size: Size): Shader {
            val shader = RuntimeShader(source)

            for (uniform in uniforms) {
                val values = uniform.values(size)

                if (uniform.array) shader.setFloatUniform(uniform.name, values)
                else when (values.size) {
                    1 -> shader.setFloatUniform(uniform.name, values[0])
                    2 -> shader.setFloatUniform(uniform.name, values[0], values[1])
                    3 -> shader.setFloatUniform(uniform.name, values[0], values[1], values[2])
                    4 -> shader.setFloatUniform(uniform.name, values[0], values[1], values[2], values[3])
                    else -> error("Invalid float uniform size.")
                }
            }

            return shader
        }

    }

    class DependsOnSize(
        @Language("AGSL") private val source: String,
        private val uniforms: List<ShaderUniform>,
    ) : AndroidRuntimeShaderBuilder {
        override fun build(size: Size): Shader = createAndroidShader(source, uniforms, size)
    }

    class Lazy(
        @Language("AGSL") private val source: String,
        private val uniforms: List<ShaderUniform>,
    ) : AndroidRuntimeShaderBuilder {
        val shader by lazy(LazyThreadSafetyMode.NONE) { createAndroidShader(source, uniforms, Size.Zero) }

        override fun build(size: Size): Shader = shader
    }
}
