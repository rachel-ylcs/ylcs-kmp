package love.yinlin.compose.image.decoder

import love.yinlin.compose.image.input.ImageSource
import love.yinlin.compose.image.input.LivePhotoImageInput
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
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

    @Test
    fun combinedBudgetAndVideoArePartOfTheSourceIdentity() {
        val cover = byteArrayOf(1, 2)
        val clip = byteArrayOf(3, 4)
        val source = ImageSource.LivePhoto(cover, clip)
        cover[0] = 0
        clip[0] = 0
        assertContentEquals(byteArrayOf(1, 2), source.photo)
        assertContentEquals(byteArrayOf(3, 4), source.video)
        LivePhotoImageInput.checkBudget(source, 4)
        assertFailsWith<IllegalArgumentException> { LivePhotoImageInput.checkBudget(source, 3) }
        assertNotEquals(LivePhotoImageInput.cacheKey(source), LivePhotoImageInput.cacheKey(ImageSource.LivePhoto(source.photo, clip)))
    }
}
