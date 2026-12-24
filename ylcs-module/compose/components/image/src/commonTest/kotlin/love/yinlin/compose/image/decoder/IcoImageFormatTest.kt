package love.yinlin.compose.image.decoder

import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class IcoImageFormatTest {
    @Test
    fun selectsSmallestAdequateEntryAndLargestForFullSize() {
        val input = ByteArrayIO(57).apply {
            writeShort(2, 1, Endian.LITTLE)
            writeShort(4, 3, Endian.LITTLE)
            for (index in 0 ..< 3) {
                val entry = 6 + index * 16
                val side = (16 shl index).toByte()
                writeByte(entry, side)
                writeByte(entry + 1, side)
                writeInt(entry + 8, 1, Endian.LITTLE)
                writeInt(entry + 12, 54 + index, Endian.LITTLE)
            }
        }
        val entries = readIcoEntries(input)
        assertEquals(IntSize(32, 32), entries.minWith(icoEntryOrder(ImageDecodeOptions(IntSize(24, 24)))).size)
        assertEquals(IntSize(64, 64), entries.minWith(icoEntryOrder(ImageDecodeOptions())).size)
        input.writeByte(38, 0)
        input.writeByte(39, 0)
        assertEquals(IntSize(256, 256), readIcoEntries(input).last().size)
        input.writeInt(50, -1, Endian.LITTLE)
        assertEquals(2, readIcoEntries(input).size)
        assertFalse(IcoImageFormat.matches(byteArrayOf(0, 0, 2, 0, 1, 0)))
    }

    @Test
    fun readsLegacyMaskAndPreservesRealAlpha() {
        val dib = ByteArrayIO(52).apply {
            writeInt(0, 40, Endian.LITTLE)
            writeInt(4, 2, Endian.LITTLE)
            writeInt(8, 2, Endian.LITTLE)
            writeShort(12, 1, Endian.LITTLE)
            writeShort(14, 32, Endian.LITTLE)
            writeInt(40, 0x00ff0000, Endian.LITTLE)
            writeInt(44, 0x000000ff, Endian.LITTLE)
            writeByte(48, 0x40)
        }
        val entry = IcoEntry(IntSize(2, 1), 32, 0, dib.size)
        assertContentEquals(intArrayOf(0xffff0000.toInt(), 0), readIcoDib(dib, entry))
        dib.writeByte(43, 0x80.toByte())
        dib.writeByte(47, 0xff.toByte())
        assertContentEquals(intArrayOf(0x80ff0000.toInt(), 0xff0000ff.toInt()), readIcoDib(dib, entry))
        assertFailsWith<IllegalArgumentException> { readIcoDib(dib, entry.copy(length = 50)) }
    }
}
