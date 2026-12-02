package love.yinlin.compose.graphics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import org.intellij.lang.annotations.Language

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class AndroidRuntimeShaderBackend(@Language("AGSL") private val source: String) : ShaderBackend {
    override fun brush(uniforms: List<ShaderUniform>): ShaderBuilder = if (uniforms.any { it.dependsOnSize }) AndroidRuntimeShaderBuilder.DependsOnSize(source, uniforms) else AndroidRuntimeShaderBuilder.Lazy(source, uniforms)

    override fun layerEffect(inputName: String): ShaderLayerEffect = AndroidRuntimeShaderLayerEffect(RuntimeShader(source), inputName)
}
