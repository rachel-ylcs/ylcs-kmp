package love.yinlin.compose.ui.image

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.data.CropRegion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImageGeometryTest {
    @Test
    fun cropIntersectsTheDisplayedImageBeforeCalculatingPercentages() {
        val state = CropImageState()
        state.imageRect = Rect(20f, 10f, 220f, 110f)
        state.frameRect = Rect(0f, 35f, 120f, 130f)
        assertEquals(CropRegion(0f, 0.25f, 0.5f, 0.75f), state.result)

        state.reset()
        assertEquals(CropRegion(0f, 0f, 0f, 0f), state.result)
    }

    @Test
    fun zoomBoundsClampPanAndIgnoreInvalidGestures() {
        val state = ImageZoomState(maxScale = 2f)
        state.updateBounds(IntSize(100, 100), Rect(0f, 0f, 100f, 100f))
        assertTrue(state.transform(Offset(50f, 50f), pan = Offset(300f, -300f), zoom = 5f))
        assertEquals(2f, state.scale)
        assertEquals(Offset(50f, -50f), state.translation)

        assertFalse(state.transform(Offset(50f, 50f), zoom = Float.NaN))
        assertEquals(2f, state.scale)
        assertEquals(Offset(50f, -50f), state.translation)
    }
}
