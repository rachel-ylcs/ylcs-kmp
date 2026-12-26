package love.yinlin.foundation.structure.bitset

import kotlin.test.*

class TestBitSet {
    @Test
    fun findsMembersAcrossWordBoundariesAndAfterGrowth() {
        val bits = BitSet()
        val values: IntArray = [0, 31, 63, 64, 65, 130, 4096]
        for (index in values) {
            assertTrue(bits.set(index))
            assertFalse(bits.set(index))
        }
        assertEquals(values.size.toLong(), bits.cardinality)
        assertEquals(63, bits.nextSetBit(32))
        assertEquals(130, bits.nextSetBit(66))
        assertEquals(-1, bits.nextSetBit(4097))
        assertTrue(bits.clear(4096))
        assertFalse(bits.clear(4096))
        assertEquals(-1, bits.nextSetBit(131))
        assertFalse(4096 in bits)
        bits.clear()
        assertTrue(bits.isEmpty)
        assertFalse(64 in bits)
        assertFailsWith<IllegalArgumentException> { bits.set(-1) }
    }

    @Test
    fun setOperationsHandleDifferentLengthsAndAliasing() {
        val left = BitSet().apply {
            set(0)
            set(63)
            set(128)
        }
        val right = BitSet().apply {
            set(63)
            set(70)
        }
        assertTrue(left.intersects(right))
        left.and(right)
        assertEquals(1L, left.cardinality)
        assertEquals(-1, left.nextSetBit(64))
        left.or(right)
        assertEquals(2L, left.cardinality)
        left.xor(right)
        assertTrue(left.isEmpty)
        left.or(right)
        left.andNot(left)
        assertTrue(left.isEmpty)
        left.or(right)
        left.and(left)
        assertEquals(2L, left.cardinality)
    }
}
