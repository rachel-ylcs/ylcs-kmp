package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.bitset.BitSet

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class BitSetBenchmark {
    @Param("1024", "65536")
    var count: Int = 1024

    private lateinit var mask: BitSet
    private lateinit var hashMask: Set<Int>

    @Setup
    open fun prepare() {
        mask = BitSet(count)
        hashMask = (0 ..< count step 3).toSet()
        for (index in 0 ..< count step 3) mask.set(index)
    }

    @Benchmark
    open fun buildAndIntersect(): Long {
        val bits = BitSet(count)
        for (index in 0 ..< count step 2) bits.set(index)
        bits.and(mask)
        return bits.cardinality
    }

    @Benchmark
    open fun hashSetBaseline(): Long {
        val values = HashSet<Int>()
        for (index in 0 ..< count step 2) values.add(index)
        values.retainAll(hashMask)
        return values.size.toLong()
    }
}
