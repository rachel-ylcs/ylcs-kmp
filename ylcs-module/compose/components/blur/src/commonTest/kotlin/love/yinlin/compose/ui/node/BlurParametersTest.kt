package love.yinlin.compose.ui.node

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BlurParametersTest {
    @Test
    fun captureRadiusAppliesDensityAndScaleAndFallbackIncreasesTintOpacity() {
        val parameters = BlurParameters(
            blurRadius = 36.dp,
            tintColor = Color.White.copy(alpha = 0.25f)
        )
        assertEquals(18f, parameters.radiusPx(density = 2f, scale = 0.25f))
        assertEquals(0.375f, parameters.fallbackTint.alpha, absoluteTolerance = 0.01f)
    }

    @Test
    fun rejectsInvalidInputAndCoercesOverflowedPhysicalRadiusToZero() {
        assertFailsWith<IllegalArgumentException> { BlurParameters(blurRadius = (-1).dp) }
        assertFailsWith<IllegalArgumentException> { BlurParameters(noiseFactor = Float.NaN) }
        assertEquals(0f, BlurParameters(blurRadius = Float.MAX_VALUE.dp).radiusPx(density = 2f))
    }
}
