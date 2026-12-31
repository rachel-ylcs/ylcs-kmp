package love.yinlin.foundation.structure.lrumap

import kotlin.test.*

class TestLruMap {
    @Test
    fun accessAndUpdatesChangeEvictionOrder() {
        val map = LruMap<String, Int>()
        map.put("a", 1)
        map.put("b", 2)
        map.put("c", 3)
        assertEquals(1, map.peek("a"))
        assertEquals("a", map.peekOldest()?.key)
        assertEquals(1, map["a"])
        assertEquals(2, map.put("b", 20))
        assertEquals(LruMap.Entry("c", 3), map.removeOldest())
        assertTrue(map.touch("a"))
        assertEquals(LruMap.Entry("b", 20), map.removeOldest())
        assertEquals(LruMap.Entry("a", 1), map.removeOldest())
        assertNull(map.removeOldest())
    }

    @Test
    fun removingEndsAndMiddleMaintainsOrder() {
        val map = LruMap<Int?, Int>()
        for (key in 0 .. 4) map.put(key, key)
        assertEquals(2, map.remove(2))
        assertEquals(0, map.remove(0))
        assertEquals(4, map.remove(4))
        assertNull(map.remove(4))
        assertFalse(map.touch(4))
        map.put(null, 5)
        assertTrue(null in map)
        assertEquals<List<Int?>>([1, 3, null], List(map.size) { map.removeOldest()!!.key })
        map.put(9, 10)
        map.clear()
        assertTrue(map.isEmpty)
        assertNull(map.peekOldest())
        map.put(11, 12)
        assertEquals(12, map.remove(11))
        assertTrue(map.isEmpty)
    }

    @Test
    fun promotingAnEndAndEvictingLastEntryAllowsReuse() {
        val map = LruMap<Int, String>(0)
        map.put(1, "one")
        map.put(2, "two")
        assertTrue(map.touch(2))
        assertEquals("one", map[1])
        assertEquals(LruMap.Entry(2, "two"), map.removeOldest())
        assertTrue(map.touch(1))
        assertEquals(LruMap.Entry(1, "one"), map.removeOldest())
        map.put(3, "three")
        assertEquals(LruMap.Entry(3, "three"), map.peekOldest())
        assertEquals("three", map.remove(3))
        assertTrue(map.isEmpty)
    }
}
