package love.yinlin.foundation.structure.unionfind

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TestUnionFind {
    @Test
    fun startsWithIndependentComponents() {
        val set = UnionFind(5)
        assertEquals(5, set.size)
        assertEquals(5, set.componentCount)
        for (index in 0 ..< 5) {
            assertEquals(index, set.find(index))
            assertEquals(1, set.componentSize(index))
            assertTrue(set.connected(index, index))
        }
        assertFalse(set.connected(0, 1))
    }

    @Test
    fun unionsComponentsAndTracksSizes() {
        val set = UnionFind(6)
        assertTrue(set.union(0, 1))
        assertFalse(set.union(1, 0))
        assertTrue(set.connected(0, 1))
        assertEquals(2, set.componentSize(0))
        assertEquals(2, set.componentSize(1))
        assertEquals(5, set.componentCount)

        assertTrue(set.union(2, 3))
        assertTrue(set.union(1, 3))
        assertEquals(4, set.componentSize(2))
        assertTrue(set.connected(0, 2))
        assertTrue(set.connected(0, 3))
        assertEquals(3, set.componentCount)

        assertFalse(set.union(4, 5).not())
        assertFalse(set.connected(4, 0))
        assertEquals(2, set.componentSize(4))
        assertEquals(2, set.componentCount)
    }

    @Test
    fun handlesLongChainsAndCompression() {
        val count = 1024
        val set = UnionFind(count)
        for (index in 0 ..< count - 1) assertTrue(set.union(index, index + 1))
        assertEquals(1, set.componentCount)
        assertEquals(count, set.componentSize(0))
        assertEquals(count, set.componentSize(count - 1))
        assertTrue(set.connected(0, count - 1))
        for (index in 0 ..< count) assertEquals(0, set.find(index))
    }

    @Test
    fun disjointGroupsStaySeparate() {
        val set = UnionFind(10)
        assertTrue(set.union(0, 1))
        assertTrue(set.union(2, 3))
        assertTrue(set.union(4, 5))
        assertFalse(set.connected(1, 2))
        assertFalse(set.connected(3, 4))
        assertEquals(7, set.componentCount)
        assertEquals(2, set.componentSize(5))
    }

    @Test
    fun emptySetAndIndexValidation() {
        val empty = UnionFind(0)
        assertEquals(0, empty.componentCount)
        assertFailsWith<IndexOutOfBoundsException> { empty.find(0) }
        assertFailsWith<IllegalArgumentException> { UnionFind(-1) }

        val set = UnionFind(3)
        assertFailsWith<IndexOutOfBoundsException> { set.find(-1) }
        assertFailsWith<IndexOutOfBoundsException> { set.find(3) }
        assertFailsWith<IndexOutOfBoundsException> { set.union(0, 3) }
        assertFailsWith<IndexOutOfBoundsException> { set.connected(3, 0) }
        assertFailsWith<IndexOutOfBoundsException> { set.componentSize(-1) }
    }

    @Test
    fun mergesBalancedGroupsAndPreservesRootSelection() {
        val set = UnionFind(32)
        var step = 1
        while (step < set.size) {
            for (index in 0 ..< set.size step step * 2) assertTrue(set.union(index + step, index))
            step *= 2
        }
        for (index in 0 ..< set.size) {
            assertEquals(31, set.find(index))
            assertEquals(32, set.componentSize(index))
        }
        assertEquals(1, set.componentCount)
        assertFalse(set.union(0, 31))
    }
}
