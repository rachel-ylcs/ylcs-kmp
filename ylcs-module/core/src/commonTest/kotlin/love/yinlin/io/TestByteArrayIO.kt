package love.yinlin.io

import love.yinlin.encoding.convert
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class TestByteArrayIO {
    @Test
    fun constructorsAndSharedBytes() {
        val raw = ByteArray(4)
        val wrapped = ByteArrayIO(raw)

        assertSame(raw, wrapped.bytes)
        assertEquals(4, wrapped.size)

        wrapped.writeInt(0, 0x01020304)
        assertContentEquals([1, 2, 3, 4], raw)

        val created = ByteArrayIO(size = 2)
        assertEquals(2, created.size)
        assertContentEquals([0, 0], created.bytes)
    }

    @Test
    fun booleanByteAndChar() {
        val io = ByteArrayIO(5)
        io.writeBoolean(0, true)
        io.writeUByte(1, UByte.MAX_VALUE)
        io.writeChar(2, '中')
        io.writeBoolean(4, false)

        assertEquals(true, io.readBoolean(0))
        assertEquals((-1).toByte(), io.readByte(1))
        assertEquals(UByte.MAX_VALUE, io.readUByte(1))
        assertEquals('中', io.readChar(2))
        assertEquals(false, io.readBoolean(4))
    }

    @Test
    fun signedIntegersRespectEndian() {
        val io = ByteArrayIO(28)
        io.writeShort(0, 0x1234.toShort())
        io.writeShort(2, 0x1234.toShort(), Endian.LITTLE)
        io.writeInt(4, 0x12345678)
        io.writeInt(8, 0x12345678, Endian.LITTLE)
        io.writeLong(12, 0x0102030405060708L)
        io.writeLong(20, 0x0102030405060708L, Endian.LITTLE)

        assertContentEquals([
            0x12, 0x34, 0x34, 0x12,
            0x12, 0x34, 0x56, 0x78,
            0x78, 0x56, 0x34, 0x12,
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
            0x08, 0x07, 0x06, 0x05, 0x04, 0x03, 0x02, 0x01,
        ], io.bytes)

        assertEquals(0x1234.toShort(), io.readShort(0))
        assertEquals(0x1234.toShort(), io.readShort(2, Endian.LITTLE))
        assertEquals(0x12345678, io.readInt(4))
        assertEquals(0x12345678, io.readInt(8, Endian.LITTLE))
        assertEquals(0x0102030405060708L, io.readLong(12))
        assertEquals(0x0102030405060708L, io.readLong(20, Endian.LITTLE))
    }

    @Test
    fun unsignedIntegersKeepAllBits() {
        val io = ByteArrayIO(15)
        io.writeUByte(0, UByte.MAX_VALUE)
        io.writeUShort(1, UShort.MAX_VALUE)
        io.writeUInt(3, UInt.MAX_VALUE)
        io.writeULong(7, ULong.MAX_VALUE)

        assertEquals(UByte.MAX_VALUE, io.readUByte(0))
        assertEquals(UShort.MAX_VALUE, io.readUShort(1))
        assertEquals(UInt.MAX_VALUE, io.readUInt(3))
        assertEquals(ULong.MAX_VALUE, io.readULong(7))
    }

    @Test
    fun wideIntegersSupportUnalignedOffsetsAndKeepAdjacentBytes() {
        for (endian in Endian.entries) {
            val io = ByteArrayIO(ByteArray(16) { 0x55 })
            val little = endian === Endian.LITTLE
            io.writeShort(1, 0xFEDCu.toShort(), endian)
            io.writeInt(3, 0x89ABCDEFu.toInt(), endian)
            io.writeLong(7, 0xFEDCBA9876543210uL.toLong(), endian)

            val expected: ByteArray = if (little) [0x55, -36, -2, -17, -51, -85, -119, 0x10, 0x32, 0x54, 0x76, -104, -70, -36, -2, 0x55] else [0x55, -2, -36, -119, -85, -51, -17, -2, -36, -70, -104, 0x76, 0x54, 0x32, 0x10, 0x55]
            assertContentEquals(expected, io.bytes)
            assertEquals(0xFEDCu.toShort(), io.readShort(1, endian))
            assertEquals(0x89ABCDEFu.toInt(), io.readInt(3, endian))
            assertEquals(0xFEDCBA9876543210uL.toLong(), io.readLong(7, endian))
        }
    }

    @Test
    fun floatingPointKeepsRawBits() {
        val io = ByteArrayIO(12)
        io.writeFloat(0, -0.0f)
        io.writeDouble(4, -12.5)

        assertEquals((-0.0f).toRawBits(), io.readFloat(0).toRawBits())
        assertEquals((-12.5).toRawBits(), io.readDouble(4).toRawBits())
    }

    @Test
    fun stringAndByteArray() {
        val text = "A中🙂"
        val textLength = text.convert().size
        val io = ByteArrayIO(textLength + 3)

        io.writeString(0, text)
        io.writeByteArray(textLength, [1, 2, 3])

        assertEquals(text, io.readString(0, textLength))
        assertContentEquals([1, 2, 3], io.readByteArray(textLength, 3))

        val copy = io.readByteArray(textLength, 3)
        copy[0] = 9
        assertEquals(1.toByte(), io.bytes[textLength])
    }

    @Test
    fun invalidRangesAndDataThrow() {
        val io = ByteArrayIO(4)

        assertFailsWith<IndexOutOfBoundsException> { io.readInt(1) }
        assertFailsWith<IndexOutOfBoundsException> { io.writeLong(0, 0x0102030405060708L) }
        assertFailsWith<IndexOutOfBoundsException> { io.writeByteArray(3, [1, 2]) }
        assertFailsWith<IllegalArgumentException> { io.readString(0, -1) }
        assertContentEquals(ByteArray(4), io.bytes)
    }

    @Test
    fun primitiveReadsRejectInvalidRanges() {
        val io = ByteArrayIO(8)
        for (index in [-1, Int.MIN_VALUE, Int.MAX_VALUE, io.size]) {
            assertFailsWith<IndexOutOfBoundsException> { io.readByte(index) }
            assertFailsWith<IndexOutOfBoundsException> { io.readShort(index) }
            assertFailsWith<IndexOutOfBoundsException> { io.readInt(index) }
            assertFailsWith<IndexOutOfBoundsException> { io.readLong(index) }
        }
        for (endian in Endian.entries) {
            assertFailsWith<IndexOutOfBoundsException> { io.readShort(7, endian) }
            assertFailsWith<IndexOutOfBoundsException> { io.readInt(5, endian) }
            assertFailsWith<IndexOutOfBoundsException> { io.readLong(1, endian) }
        }
        assertFailsWith<IndexOutOfBoundsException> { io.readUByte(8) }
        assertFailsWith<IndexOutOfBoundsException> { io.readChar(7) }
        assertFailsWith<IndexOutOfBoundsException> { io.readFloat(5) }
        assertFailsWith<IndexOutOfBoundsException> { io.readDouble(1) }
    }

    @Test
    fun primitiveWritesRejectInvalidRangesWithoutChangingBytes() {
        val original = ByteArray(8) { 0x55 }
        val io = ByteArrayIO(original.copyOf())
        for (index in [-1, Int.MIN_VALUE, Int.MAX_VALUE, io.size]) {
            assertFailsWith<IndexOutOfBoundsException> { io.writeByte(index, 0x12) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeShort(index, 0x1234) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeInt(index, 0x12345678) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeLong(index, 0x0102030405060708L) }
        }
        for (endian in Endian.entries) {
            assertFailsWith<IndexOutOfBoundsException> { io.writeShort(7, 0x1234, endian) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeInt(5, 0x12345678, endian) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeLong(1, 0x0102030405060708L, endian) }
            assertContentEquals(original, io.bytes)
        }
        assertFailsWith<IndexOutOfBoundsException> { io.writeBoolean(8, true) }
        assertFailsWith<IndexOutOfBoundsException> { io.writeChar(7, '中') }
        assertFailsWith<IndexOutOfBoundsException> { io.writeFloat(5, 12.5f) }
        assertFailsWith<IndexOutOfBoundsException> { io.writeDouble(1, 12.5) }
        assertContentEquals(original, io.bytes)
    }

    @Test
    fun variableReadsRejectNegativeLengthsAndOverflow() {
        val io = ByteArrayIO(4)
        for (length in [-1, Int.MIN_VALUE]) {
            assertFailsWith<IllegalArgumentException> { io.readString(0, length) }
            assertFailsWith<IllegalArgumentException> { io.readByteArray(0, length) }
        }
        for (index in [-1, Int.MIN_VALUE, Int.MAX_VALUE, io.size + 1]) {
            assertFailsWith<IndexOutOfBoundsException> { io.readString(index, 0) }
            assertFailsWith<IndexOutOfBoundsException> { io.readByteArray(index, 0) }
        }
        assertFailsWith<IndexOutOfBoundsException> { io.readString(3, 2) }
        assertFailsWith<IndexOutOfBoundsException> { io.readByteArray(3, 2) }
        assertFailsWith<IndexOutOfBoundsException> { io.readString(1, Int.MAX_VALUE) }
        assertFailsWith<IndexOutOfBoundsException> { io.readByteArray(1, Int.MAX_VALUE) }
    }

    @Test
    fun bulkWritesRejectInvalidRangesWithoutChangingBytes() {
        val original: ByteArray = [1, 2, 3, 4]
        val io = ByteArrayIO(original.copyOf())
        for (index in [-1, Int.MIN_VALUE, Int.MAX_VALUE, io.size + 1]) {
            assertFailsWith<IndexOutOfBoundsException> { io.writeByteArray(index, [0x12, 0x34]) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeString(index, "中") }
            assertFailsWith<IndexOutOfBoundsException> { io.writeByteArray(index, []) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeString(index, "") }
        }
        assertFailsWith<IndexOutOfBoundsException> { io.writeByteArray(3, [0x12, 0x34]) }
        assertFailsWith<IndexOutOfBoundsException> { io.writeString(2, "中") }
        assertFailsWith<IndexOutOfBoundsException> { io.writeByteArray(io.size, [1]) }
        assertFailsWith<IndexOutOfBoundsException> { io.writeString(io.size, "x") }
        assertContentEquals(original, io.bytes)
    }

    @Test
    fun emptyRangesAtEndAreAllowed() {
        for (size in [0, 4]) {
            val io = ByteArrayIO(size)
            assertEquals("", io.readString(size, 0))
            assertContentEquals(ByteArray(0), io.readByteArray(size, 0))
            io.writeString(size, "")
            io.writeByteArray(size, [])
            assertContentEquals(ByteArray(size), io.bytes)
            assertFailsWith<IndexOutOfBoundsException> { io.readByte(size) }
            assertFailsWith<IndexOutOfBoundsException> { io.writeByte(size, 1) }
        }
    }
}
