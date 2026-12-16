package love.yinlin.compose.game.viewport

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class CameraViewportTest {
    @Test
    fun fixedViewportCentersTheLetterboxInATallerWindow() {
        val viewport = Viewport.Fixed(320, 180)

        assertEquals(IntRect(0, 44, 800, 494), viewport.applyWindowBounds(800, 538))
    }

    @Test
    fun pointerConversionDistinguishesScreenAndWorldSpaceUnderCameraZoom() {
        val camera = Camera(Camera.Config())
        camera.updateViewport(IntSize(640, 360), Viewport.Fixed(320, 180))
        camera.updateScale(2f)
        camera.updatePosition(Offset(30f, 40f))

        val canvas = Size(640f, 360f)
        val pointer = Offset(360f, 220f)
        assertEquals(Offset(180f, 110f), camera.transformPointer(true, pointer, canvas))
        assertEquals(Offset(40f, 50f), camera.transformPointer(false, pointer, canvas))
    }
}
