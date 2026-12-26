package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.bloomfilter.BloomFilter

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class BloomFilterBenchmark {
    @Param("1024", "65536")
    var count: Int = 1024

    private lateinit var filter: BloomFilter

    @Setup
    open fun prepare() {
        filter = BloomFilter(count)
        for (index in 0 ..< count) filter.add(index.toLong())
    }

    @Benchmark
    open fun build(): Int {
        val result = BloomFilter(count)
        var changed = 0
        for (index in 0 ..< count) if (result.add(index.toLong())) changed++
        return changed
    }

    @Benchmark
    open fun hits(): Int {
        var hits = 0
        for (index in 0 ..< count) if (filter.mightContain(index.toLong())) hits++
        return hits
    }

    @Benchmark
    open fun misses(): Int {
        var hits = 0
        for (index in count ..< count * 2) if (filter.mightContain(index.toLong())) hits++
        return hits
    }
}
