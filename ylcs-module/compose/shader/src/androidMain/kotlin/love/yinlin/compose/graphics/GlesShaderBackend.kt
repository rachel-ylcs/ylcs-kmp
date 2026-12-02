package love.yinlin.compose.graphics

import org.intellij.lang.annotations.Language

internal class GlesShaderBackend(@Language("AGSL") private val source: String) : ShaderBackend {
    private val fragmentSource by lazy(LazyThreadSafetyMode.NONE) { toGlesFragmentSource(source) }

    override fun brush(uniforms: List<ShaderUniform>): ShaderBuilder = GlesShaderBuilder(fragmentSource, uniforms)
}
