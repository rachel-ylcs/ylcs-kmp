package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.multimap.MultiMap

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class MultiMapBenchmark {
    @Param("128", "2048")
    var keys: Int = 128

    @Param("1", "8", "32")
    var valuesPerKey: Int = 8

    @Benchmark
    open fun insertQueryAndRemove(): Int {
        val map = MultiMap<Int, Int>(keys * 2)
        for (value in 0 ..< valuesPerKey) {
            for (key in 0 ..< keys) map.put(key, value)
        }
        var checksum = 0
        for (value in 0 ..< valuesPerKey) {
            for (key in 0 ..< keys) {
                checksum += map.count(key)
                map.remove(key, value)
            }
        }
        return checksum + map.size
    }

    @Benchmark
    open fun nestedHashMapBaseline(): Int {
        val map = HashMap<Int, MutableSet<Int>>(keys * 2)
        var size = 0
        for (value in 0 ..< valuesPerKey) {
            for (key in 0 ..< keys) {
                if (map.getOrPut(key) { HashSet() }.add(value)) size++
            }
        }
        var checksum = 0
        for (value in 0 ..< valuesPerKey) {
            for (key in 0 ..< keys) {
                val group = map.getValue(key)
                checksum += group.size
                if (group.remove(value)) size--
                if (group.isEmpty()) map.remove(key)
            }
        }
        return checksum + size
    }
}
