package love.yinlin.compose.graphics

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ShaderBrush
import org.intellij.lang.annotations.Language

@Stable
class ShaderProgram(@Language("AGSL") source: String) {
    init {
        require(source.isNotBlank()) { "Shader source must not be empty." }
    }

    private val backend: ShaderBackend = createShaderBackend(source)

    fun brush(uniforms: ShaderUniforms.() -> Unit = {}): ShaderBrush = ShaderSizeBrush(backend.brush(ShaderUniforms().apply(uniforms).snapshot()))

    fun layerEffect(inputName: String): ShaderLayerEffect? = backend.layerEffect(inputName)
}
