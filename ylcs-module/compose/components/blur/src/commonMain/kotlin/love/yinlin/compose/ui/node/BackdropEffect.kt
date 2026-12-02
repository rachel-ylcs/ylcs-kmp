package love.yinlin.compose.ui.node

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.layer.GraphicsLayer
import love.yinlin.compose.graphics.LayerEffectFilters
import love.yinlin.compose.graphics.ShaderLayerEffect
import love.yinlin.compose.graphics.ShaderProgram
import love.yinlin.extension.catchingDefault
import org.intellij.lang.annotations.Language

internal class BackdropEffect(private val grainSource: BlurGrain) {
    companion object {
        // The overlap term follows W3C Compositing and Blending Level 1, section 10.1.10.
        @Language("AGSL")
        private const val BACKDROP_SHADER = """
uniform shader backdrop;
uniform shader grain;
uniform float grainAmount;
layout(color) uniform half4 overlayColor;

half softLightSlope(half base, half strength) {
    if (strength <= 0.0) return base * (1.0 - base);
    half lifted = base <= 0.25 ? ((16.0 * base - 12.0) * base + 4.0) * base : sqrt(base);
    return lifted - base;
}

half4 main(float2 position) {
    half4 base = backdrop.eval(position);
    half4 grainPixel = grain.eval(position) * grainAmount;
    half3 rgb = grainPixel.rgb;
    if (base.a > 0.0) {
        half3 straight = base.rgb / base.a;
        half3 strength = 2.0 * grainPixel.rgb - grainPixel.a;
        half3 slope = half3(
            softLightSlope(straight.r, strength.r),
            softLightSlope(straight.g, strength.g),
            softLightSlope(straight.b, strength.b)
        );
        rgb = base.rgb + grainPixel.rgb * (1.0 - base.a) + base.a * strength * slope;
    }
    half alpha = base.a + grainPixel.a * (1.0 - base.a);
    return half4(overlayColor.rgb * overlayColor.a, overlayColor.a)
        + half4(rgb, alpha) * (1.0 - overlayColor.a);
}
"""

        private val backdropProgram by lazy { ShaderProgram(BACKDROP_SHADER) }
    }

    private var bindings: ShaderLayerEffect? = null
    private var tryShader = LayerEffectFilters.prefersSoftLightShader
    private var input: RenderEffect? = null
    private var output: RenderEffect? = null
    private var invalidated = true
    private var radius = 0f
    private var amount = 0f
    private var scale = 0f
    private var tint = Color.Unspecified

    fun invalidate() {
        invalidated = true
    }

    fun install(layer: GraphicsLayer, radius: Float, tint: Color, amount: Float, scale: Float) {
        if (invalidated || this.radius != radius || this.tint != tint || this.amount != amount || this.scale != scale) {
            layer.renderEffect = null
            val resetInput = invalidated || this.radius != radius
            invalidated = true
            releaseOutput()
            if (resetInput) releaseInput()
            val blurred = input ?: LayerEffectFilters.blur(radius).also { input = it }
            output = decorate(blurred, tint, amount, scale)
            this.radius = radius
            this.tint = tint
            this.amount = amount
            this.scale = scale
            invalidated = false
        }
        if (layer.renderEffect !== output) layer.renderEffect = output
    }

    private fun decorate(blurred: RenderEffect, tint: Color, amount: Float, scale: Float): RenderEffect {
        val grain = if (amount > 0f) grainSource.shader(scale) else null
        val combined = if (grain != null && tint != Color.Transparent) combine(blurred, grain, amount, tint) else null
        return when {
            combined != null -> combined
            grain != null || tint != Color.Transparent -> LayerEffectFilters.softLight(blurred, grain, amount, tint)
            else -> blurred
        }
    }

    private fun combine(input: RenderEffect, grain: Shader, amount: Float, tint: Color): RenderEffect? {
        if (!tryShader) return null

        return catchingDefault(default = { failure ->
            if (failure !is RuntimeException) throw failure
            bindings?.close()
            bindings = null
            tryShader = false
            null
        }) {
            val shader = bindings ?: backdropProgram.layerEffect("backdrop")?.also { bindings = it }
            if (shader == null) {
                tryShader = false
                return null
            }
            shader.shader("grain", grain)
            shader.float("grainAmount", amount)
            shader.color("overlayColor", tint)
            shader.applyTo(input)
        }
    }

    private fun releaseOutput() {
        val previous = output
        output = null
        if (previous != null && previous !== input) LayerEffectFilters.release(previous)
    }

    private fun releaseInput() {
        input?.let(LayerEffectFilters::release)
        input = null
    }

    fun release() {
        releaseOutput()
        releaseInput()
        bindings?.close()
        bindings = null
        grainSource.release()
    }
}
