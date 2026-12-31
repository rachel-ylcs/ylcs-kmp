package love.yinlin.foundation.structure.ringbuffer

import kotlin.test.*

class TestRingBuffer {
    @Test
    fun wrapsAndKeepsNewestValues() {
        val buffer = RingBuffer<Int>(3)
        buffer.appendAll(1 .. 5)
        assertEquals([3, 4, 5], buffer.toList())
        assertEquals(4, buffer[1])
        assertFailsWith<IndexOutOfBoundsException> { buffer[3] }
        buffer.clear()
        assertTrue(buffer.isEmpty())
        buffer.append(8)
        assertEquals([8], buffer.toList())
    }

    @Test
    fun acceptsNullsAndZeroCapacity() {
        val buffer = RingBuffer<String?>(1)
        buffer.append("old")
        buffer.append(null)
        assertEquals<List<String?>>([null], buffer.toList())
        val sink = RingBuffer<Int>(0)
        sink.appendAll(1 .. 2)
        sink.clear()
        assertTrue(sink.isEmpty())
        assertFailsWith<IllegalArgumentException> { RingBuffer<Int>(-1) }
    }

    @Test
    fun canAppendItsOwnContents() {
        val buffer = RingBuffer<Int>(4)
        buffer.appendAll([1, 2, 3])
        buffer.appendAll(buffer)
        assertEquals([3, 1, 2, 3], buffer.toList())
    }

    @Test
    fun readsAcrossTheWrapBoundaryAfterClearAndRefill() {
        val buffer = RingBuffer<Int>(5)
        buffer.appendAll(0 ..< 7)
        assertEquals([2, 3, 4, 5, 6], buffer.toList())
        assertEquals([3, 4, 5], buffer.subList(1, 4).toList())
        buffer.clear()
        buffer.appendAll(10 ..< 14)
        assertEquals([10, 11, 12, 13], buffer.toList())
        buffer.append(14)
        buffer.append(15)
        assertEquals([11, 12, 13, 14, 15], buffer.toList())
    }

    @Test
    fun appendsWrappedBuffersOfDifferentCapacities() {
        val source = RingBuffer<Int?>(7)
        source.appendAll(0 ..< 10)
        source.append(null)
        val target = RingBuffer<Int?>(4)
        target.appendAll([10, 11, 12, 13, 14, 15])
        target.appendAll(source)
        assertEquals<List<Int?>>([7, 8, 9, null], target.toList())
        target.appendAll(target)
        assertEquals<List<Int?>>([7, 8, 9, null], target.toList())
        target.append(16)
        assertEquals<List<Int?>>([8, 9, null, 16], target.toList())
        val larger = RingBuffer<Int?>(10)
        larger.append(42)
        larger.appendAll(target)
        assertEquals<List<Int?>>([42, 8, 9, null, 16], larger.toList())
    }
}
