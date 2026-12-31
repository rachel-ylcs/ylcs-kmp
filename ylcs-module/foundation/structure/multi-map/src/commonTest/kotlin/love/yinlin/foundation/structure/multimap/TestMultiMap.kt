package love.yinlin.foundation.structure.multimap

import kotlin.test.*

class TestMultiMap {
    @Test
    fun pairUniquenessAndEmptyGroupRemoval() {
        val map = MultiMap<String?, Int?>()
        assertTrue(map.put(null, null))
        assertFalse(map.put(null, null))
        assertTrue(map.put("a", null))
        assertTrue(map.put("a", 2))
        assertEquals(3, map.size)
        assertEquals(2, map.keyCount)
        assertEquals(2, map.count("a"))
        assertTrue(map.remove(null, null))
        assertFalse(map.remove(null, null))
        assertFalse(map.containsKey(null))
        assertEquals(1, map.keyCount)
        assertEquals<Set<Int?>>([null, 2], map.removeAll("a"))
        assertTrue(map.isEmpty)
        assertEquals(0, map.size)
    }

    @Test
    fun largeGroupsPreserveValuesAndPairCounts() {
        val map = MultiMap<Int, Int?>()
        assertTrue(map.put(1, null))
        for (value in 0 ..< 32) assertTrue(map.put(1, value))
        assertTrue(map.contains(1, null))
        assertFalse(map.put(1, 8))
        for (value in 0 ..< 16) assertTrue(map.remove(1, value))
        val remaining = map.removeAll(1)
        assertEquals(17, remaining.size)
        assertTrue(null in remaining)
        assertTrue((16 ..< 32).all { it in remaining })
        assertEquals(0, map.size)
        assertTrue(map.isEmpty)
    }

    @Test
    fun snapshotsSurviveUpdates() {
        val map = MultiMap<Int, String>()
        map.put(1, "one")
        val snapshot = map[1]
        map.put(1, "other")
        val visited = HashSet<String>()
        map.forEachValue(1) { visited.add(it) }
        assertEquals<Set<String>>(["one", "other"], visited)
        assertEquals<Set<String>>(["one"], snapshot)
        map.clear()
        assertTrue(map[1].isEmpty())
        assertEquals(0, map.size)
    }

    @Test
    fun nullableSingletonsPromoteAndKeepIndependentSnapshots() {
        val map = MultiMap<Int, String?>()
        assertTrue(map.put(1, null))
        val singleton = map[1]
        assertTrue(map.put(1, "value"))
        assertFalse(map.put(1, null))
        assertTrue(map.remove(1, null))
        assertEquals<Set<String?>>([null], singleton)
        assertEquals<Set<String?>>(["value"], map.removeAll(1))
        assertTrue(map.put(1, null))
        assertTrue(map.contains(1, null))
        assertEquals<Set<String?>>([null], map.removeAll(1))
        assertTrue(map.isEmpty)
    }
}
