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
}
