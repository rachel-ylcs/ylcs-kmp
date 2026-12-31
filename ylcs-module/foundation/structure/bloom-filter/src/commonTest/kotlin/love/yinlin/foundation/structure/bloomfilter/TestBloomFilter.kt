package love.yinlin.foundation.structure.bloomfilter

import kotlin.test.*

class TestBloomFilter {
    @Test
    fun hasNoFalseNegativesAndCanBeCleared() {
        val filter = BloomFilter(1000)
        val keys: LongArray = [Long.MIN_VALUE, Long.MAX_VALUE, 0L, -1L, 1L]
        for (key in keys) {
            assertTrue(filter.add(key))
            assertFalse(filter.add(key))
        }
        for (key in keys) assertTrue(filter.mightContain(key))
        filter.clear()
        for (key in keys) assertFalse(filter.mightContain(key))
    }

    @Test
    fun keepsFalsePositivesLowForFixedDisjointKeys() {
        val count = 10_000
        val filter = BloomFilter(count)
        for (index in 0 ..< count) filter.add(index.toLong())
        for (index in 0 ..< count) assertTrue(filter.mightContain(index.toLong()))
        val falsePositives = (count ..< 2 * count).count { filter.mightContain(it.toLong()) }
        assertTrue(falsePositives < 150, "false positives: $falsePositives")
    }

    @Test
    fun smallFiltersCanTargetLowFalsePositiveRates() {
        val filter = BloomFilter(1, 0.000001)
        filter.add(0L)
        assertTrue(filter.mightContain(0L))
        val falsePositives = (1L .. 50_000L).count(filter::mightContain)
        assertTrue(falsePositives <= 2, "false positives: $falsePositives")
    }

    @Test
    fun sizingAccountsForOneProbeAtHighTargetRates() {
        val filter = BloomFilter(100_000, 0.9)
        assertEquals(1, filter.hashCount)
        assertTrue(filter.bitSize >= 43_430)
    }

    @Test
    fun validatesSizing() {
        assertFailsWith<IllegalArgumentException> { BloomFilter(0) }
        assertFailsWith<IllegalArgumentException> { BloomFilter(1, Double.NaN) }
        assertFailsWith<IllegalArgumentException> { BloomFilter(1, 1.0) }
        assertFailsWith<IllegalArgumentException> { BloomFilter(Int.MAX_VALUE, 0.01) }
    }

    @Test
    fun oneProbeHandlesSignBitsAndDoesNotChangeExistingEntries() {
        val filter = BloomFilter(4096, 0.9)
        assertEquals(1, filter.hashCount)
        for (key in -1024L ..< 1024L) {
            filter.add(key)
            assertFalse(filter.add(key))
        }
        for (key in -1024L ..< 1024L) assertTrue(filter.mightContain(key))
        filter.clear()
        for (key in -1024L ..< 1024L) assertFalse(filter.mightContain(key))
    }
}
