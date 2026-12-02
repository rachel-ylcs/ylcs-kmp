package love.yinlin.compose.ui.node

import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import kotlinx.coroutines.Job
import org.jetbrains.skia.Shader as SkiaShader

internal actual fun createBlurGrain(node: CompositionLocalConsumerModifierNode): BlurGrain = SkiaBlurGrain()

internal actual fun DrawScope.supportsBlur(): Boolean = true

internal actual fun needsBlurInvalidationWorkaround(): Boolean = false

internal actual fun BlurSourceNode.observeBlurWindow(): Job? = null

private class SkiaBlurGrain : BlurGrain {
    private var native: SkiaShader? = null
    private var cached: Shader? = null

    override fun shader(scale: Float): Shader {
        cached?.let { return it }
        val grain = SkiaShader.makeFractalNoise(0.44f, 0.44f, 4, 31f)
        native = grain
        return grain.asComposeShader().also { cached = it }
    }

    override fun release() {
        cached = null
        native?.close()
        native = null
    }
}
