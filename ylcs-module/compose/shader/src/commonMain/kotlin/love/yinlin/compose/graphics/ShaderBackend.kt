package love.yinlin.compose.graphics

import org.intellij.lang.annotations.Language

internal interface ShaderBackend {
    fun brush(uniforms: List<ShaderUniform>): ShaderBuilder
    fun layerEffect(inputName: String): ShaderLayerEffect? = null
}

internal expect fun createShaderBackend(@Language("AGSL") source: String): ShaderBackend
