// The painter probe builds a fixture without the Android drawable resource loader.
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package love.yinlin.harmony.verification

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.animation.graphics.vector.AnimatedVectorTarget
import androidx.compose.animation.graphics.vector.ObjectAnimator
import androidx.compose.animation.graphics.vector.PropertyValuesHolder2D
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal const val VECTOR_DISTANCE = 20
internal const val VECTOR_MARKER = 0xFF62D6C6.toInt()

internal fun probeAnimatedVector(): AnimatedImageVector {
    val image = ImageVector.Builder("motion path", 32.dp, 16.dp, 32f, 16f).group(name = "moving") {
        path(fill = SolidColor(Color(VECTOR_MARKER))) {
            moveTo(2f, 2f)
            lineTo(10f, 2f)
            lineTo(10f, 10f)
            lineTo(2f, 10f)
            close()
        }
    }.build()
    val motion = PropertyValuesHolder2D("translateX", "translateY",
        [PathNode.MoveTo(0f, 0f), PathNode.LineTo(VECTOR_DISTANCE.toFloat(), 0f)], LinearEasing)
    return AnimatedImageVector(image, [AnimatedVectorTarget("moving", ObjectAnimator(5000, 0, 0, RepeatMode.Restart, [motion]))])
}
