package love.yinlin.compose.image.livephoto

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LivePhotoDecoderTest {
    @Test
    fun preservesClipDurationIncludingThePartialFrameAndReturnsToTheCover() {
        val durations = checkNotNull(LivePhotoDecoder.timeline(140))
        assertContentEquals(intArrayOf(67, 67, 67, 6, 0), durations)
        assertEquals(140, durations.drop(1).sum())
        assertNull(LivePhotoDecoder.timeline(0))
        assertNull(LivePhotoDecoder.timeline(10001))
    }
}
