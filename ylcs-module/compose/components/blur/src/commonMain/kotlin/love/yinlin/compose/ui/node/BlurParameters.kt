package love.yinlin.compose.ui.node

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

@Stable
data class BlurParameters(
    val blurRadius: Dp = 20.dp,
    val backgroundColor: Color = Color.Transparent,
    val tintColor: Color = Color.Transparent,
    val noiseFactor: Float = 0.15f,
    val qualityFraction: Float = 0.5f,
) {
    init {
        val radius = blurRadius.value
        require(radius.isFinite() && radius.compareTo(0f) >= 0) { "blurRadius must be finite and non-negative." }
        require(backgroundColor.isSpecified && tintColor.isSpecified) { "Blur colors must be specified." }
        require(noiseFactor in 0f .. 1f) { "noiseFactor must be in 0..1." }
        require(qualityFraction in 0f .. 1f) { "qualityFraction must be in 0..1." }
    }

    internal val inputScale: Float = 0.5f * sqrt(1f + 3f * qualityFraction)

    internal val clipToSource: Boolean = backgroundColor.alpha > 0f && backgroundColor.alpha < 0.9f

    internal val effectTint: Color = if (tintColor.alpha >= 0.005f) tintColor else Color.Transparent

    internal val fallbackTint: Color get() = tintColor.copy(alpha = (tintColor.alpha * (1f + blurRadius.value / 72f)).coerceAtMost(1f))

    internal fun radiusPx(density: Float, scale: Float = 1f): Float {
        val radius = blurRadius.value * scale * density
        // Kotlin/JS can keep a finite result beyond the Float range.
        return if (radius in -Float.MAX_VALUE .. Float.MAX_VALUE) radius else 0f
    }
}
