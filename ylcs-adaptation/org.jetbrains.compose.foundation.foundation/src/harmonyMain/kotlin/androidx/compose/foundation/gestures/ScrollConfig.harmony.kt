package androidx.compose.foundation.gestures

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

internal actual fun CompositionLocalConsumerModifierNode.platformScrollConfig(): ScrollConfig = HarmonyScrollConfig

private object HarmonyScrollConfig : ScrollConfig {
    override fun Density.calculateMouseWheelScroll(event: PointerEvent, bounds: IntSize): Offset {
        val wheelStep = -48.dp.toPx()
        return event.changes.fold(Offset.Zero) { offset, change -> offset + change.scrollDelta * wheelStep }
    }
}
