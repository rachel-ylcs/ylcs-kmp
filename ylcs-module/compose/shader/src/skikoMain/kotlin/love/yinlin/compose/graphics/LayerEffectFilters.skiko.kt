package love.yinlin.compose.graphics

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.skiaImageFilter
import androidx.compose.ui.graphics.skiaShader
import androidx.compose.ui.graphics.toArgb
import love.yinlin.extension.cleaning
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.impl.use

actual object LayerEffectFilters {
    actual val prefersSoftLightShader: Boolean = false

    actual fun blur(radius: Float): RenderEffect {
        val filter = if (radius > 0f) {
            val sigma = radius * 0.57735f + 0.5f
            ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        }
        else ImageFilter.makeOffset(0f, 0f, input = null, crop = null)

        return filter.asComposeRenderEffect()
    }

    actual fun softLight(input: RenderEffect, texture: Shader?, opacity: Float, tint: Color): RenderEffect {
        val base = input.skiaImageFilter
        val blend = texture?.let { shader ->
            textureInput(shader, opacity).use { overlay ->
                ImageFilter.makeBlend(BlendMode.SOFT_LIGHT, base, overlay, crop = null)
            }
        }

        if (tint.alpha == 0f) return blend?.asComposeRenderEffect() ?: input

        cleaning({
            val color = ColorFilter.makeBlend(tint.toArgb(), BlendMode.SRC_OVER)
            return cleaning({
                ImageFilter.makeColorFilter(color, blend ?: base, crop = null).asComposeRenderEffect()
            }) {
                color?.close()
            }
        }) {
            blend?.close()
        }
    }

    private fun textureInput(texture: Shader, opacity: Float): ImageFilter {
        val source = ImageFilter.makeShader(texture.skiaShader, crop = null)

        if (opacity == 1f) return source

        return source.use {
            val alphaOnly = ColorMatrix(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, opacity, 0f,
            )
            ColorFilter.makeMatrix(alphaOnly).use { ImageFilter.makeColorFilter(it, source, crop = null) }
        }
    }

    actual fun release(effect: RenderEffect) = effect.skiaImageFilter.close()
}
