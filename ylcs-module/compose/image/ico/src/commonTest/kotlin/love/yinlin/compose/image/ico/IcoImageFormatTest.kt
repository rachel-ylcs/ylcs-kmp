package love.yinlin.compose.image.ico

import love.yinlin.compose.image.core.ImageSize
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
        val entries = Ico.readEntries(input)
        assertEquals(ImageSize(32, 32), entries.minWith(Ico.entryOrder(ImageSize(24, 24), scaleToFill = false)).size)
        assertEquals(ImageSize(64, 64), entries.minWith(Ico.entryOrder(null, scaleToFill = false)).size)
        input.writeByte(38, 0)
        input.writeByte(39, 0)
        assertEquals(ImageSize(256, 256), Ico.readEntries(input).last().size)
        input.writeInt(50, -1, Endian.LITTLE)
        assertEquals(2, Ico.readEntries(input).size)
        assertFalse(Ico.matches(byteArrayOf(0, 0, 2, 0, 1, 0)))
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
        val entry = IcoEntry(ImageSize(2, 1), 32, 0, dib.size)
        assertContentEquals(intArrayOf(0xffff0000.toInt(), 0), Ico.readDib(dib, entry))
        dib.writeByte(43, 0x80.toByte())
        dib.writeByte(47, 0xff.toByte())
        assertContentEquals(intArrayOf(0x80ff0000.toInt(), 0xff0000ff.toInt()), Ico.readDib(dib, entry))
        assertFailsWith<IllegalArgumentException> { Ico.readDib(dib, entry.copy(length = 50)) }
    }
}
