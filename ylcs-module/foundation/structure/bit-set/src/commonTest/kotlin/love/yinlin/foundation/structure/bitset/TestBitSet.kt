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

    @Test
    fun preservesBitIndexesAcross32And64BitBoundaries() {
        val bits = BitSet(32)
        val indexes: IntArray = [30, 31, 32, 33, 62, 63, 64, 65]
        for (index in indexes) assertTrue(bits.set(index))
        for (index in indexes) assertEquals(index, bits.nextSetBit(index))
        assertTrue(bits.clear(31))
        assertTrue(bits.clear(63))
        assertEquals(32, bits.nextSetBit(31))
        assertEquals(64, bits.nextSetBit(63))
        bits.xor(bits)
        assertEquals(-1, bits.nextSetBit(0))
        assertTrue(bits.set(63))
        assertEquals(1L, bits.cardinality)
    }

    @Test
    fun intersectionClearsUnusedWordsBeforeTheyBecomeVisibleAgain() {
        val bits = BitSet(256)
        bits.set(3)
        bits.set(73)
        bits.set(190)
        val mask = BitSet().apply { set(3) }
        bits.and(mask)
        assertEquals(1L, bits.cardinality)
        assertTrue(bits.set(191))
        assertEquals(191, bits.nextSetBit(4))
        assertEquals(2L, bits.cardinality)
        assertFalse(73 in bits)
        assertFalse(190 in bits)
    }
}
