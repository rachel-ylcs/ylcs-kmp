package love.yinlin.compose.graphics

import org.intellij.lang.annotations.Language
import org.jetbrains.skia.RuntimeEffect

internal actual fun createShaderBackend(@Language("AGSL") source: String): ShaderBackend = SkikoShaderBackend(RuntimeEffect.makeForShader(source))
