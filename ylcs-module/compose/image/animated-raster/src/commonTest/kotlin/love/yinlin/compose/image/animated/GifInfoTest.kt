package love.yinlin.compose.image.animated

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class GifInfoTest {
    @Test
    fun readsFrameDurationsAndStopsAfterTheFirstFrameWhenRequested() {
        val header: ByteArray = "GIF89a".encodeToByteArray() + byteArrayOf(1, 0, 1, 0, 0x80.toByte(), 0, 0, 0, 0, 0, -1, -1, -1)
        val loop = byteArrayOf(0x21, -1, 11) + "NETSCAPE2.0".encodeToByteArray() + byteArrayOf(3, 1, 2, 0, 0)
        val data = header + loop + frame(5) + frame(1) + byteArrayOf(0x3b)

        val animation = GifInfo(data)
        assertEquals(2, animation.repeatCount)
        assertContentEquals(intArrayOf(50, 100), animation.durations)
        assertContentEquals(intArrayOf(50), GifInfo(data, firstFrameOnly = true).durations)
    }

    private fun frame(delay: Byte): ByteArray =
        byteArrayOf(0x21, -7, 4, 0, delay, 0, 0, 0, 0x2c, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0)
}
