package love.yinlin.compose.ui.layout

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReorderingTargetTest {
    @Test
    fun fastDragFindsTheLastCrossedEligibleRow() {
        val items = List(4) { ReorderingLayout.Item(it, it, Offset(0f, it * 20f), Size(40f, 20f)) }
        val info = ReorderingLayout.Info(items, Orientation.Vertical, 80f, 0, items.size, isList = true)
        val first = items.first()
        val movement = Offset(0f, 45f)

        assertEquals(items[2], ReorderingHitTest.target(info, first, movement, movement, [1, 2, 3]))
        assertEquals(items[1], ReorderingHitTest.target(info, first, movement, movement, [1, 3]))
        assertNull(ReorderingHitTest.target(info, first, movement, Offset.Zero, [1, 2, 3]))
    }
}
