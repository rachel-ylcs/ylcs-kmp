package love.yinlin.compose.graphics

import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.toArgb

actual object LayerEffectFilters {
    actual val prefersSoftLightShader: Boolean @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU) get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @RequiresApi(Build.VERSION_CODES.S)
    actual fun blur(radius: Float): RenderEffect = when {
        radius > 0f -> AndroidRenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP)
        else -> AndroidRenderEffect.createOffsetEffect(0f, 0f)
    }.asComposeRenderEffect()

    @RequiresApi(Build.VERSION_CODES.S)
    actual fun softLight(input: RenderEffect, texture: Shader?, opacity: Float, tint: Color): RenderEffect {
        if (texture == null && tint.alpha == 0f) return input

        var native = input.asAndroidRenderEffect()

        if (texture != null) {
            val grain = AndroidRenderEffect.createShaderEffect(texture)

            val overlay = if (opacity == 1f) grain else {
                val alphaOnly = ColorMatrix().apply { setScale(1f, 1f, 1f, opacity) }
                AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(alphaOnly), grain)
            }

            native = AndroidRenderEffect.createBlendModeEffect(native, overlay, BlendMode.SOFT_LIGHT)
        }

        if (tint.alpha > 0f) {
            val filter = BlendModeColorFilter(tint.toArgb(), BlendMode.SRC_OVER)
            native = AndroidRenderEffect.createColorFilterEffect(filter, native)
        }

        return native.asComposeRenderEffect()
    }

    actual fun release(effect: RenderEffect) = Unit
}
