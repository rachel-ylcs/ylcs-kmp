package love.yinlin.compose.graphics

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader

expect object LayerEffectFilters {
    val prefersSoftLightShader: Boolean

    fun blur(radius: Float): RenderEffect

    fun softLight(input: RenderEffect, texture: Shader?, opacity: Float, tint: Color): RenderEffect

    fun release(effect: RenderEffect)
}
