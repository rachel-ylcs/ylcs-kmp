package love.yinlin.compose.graphics

import android.os.Build
import org.intellij.lang.annotations.Language

internal actual fun createShaderBackend(@Language("AGSL") source: String): ShaderBackend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AndroidRuntimeShaderBackend(source) else GlesShaderBackend(source)
