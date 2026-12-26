package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.lrumap.LruMap

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class LruMapBenchmark {
    @Param("256", "4096")
    var capacity: Int = 256

    @Benchmark
    open fun hitsAndEvictions(): Int {
        val map = LruMap<Int, Int>(capacity * 2)
        for (key in 0 ..< capacity) map.put(key, key)
        var checksum = 0
        for (key in capacity ..< capacity * 8) {
            checksum += map[key - capacity / 2] ?: 0
            checksum += map.removeOldest()?.value ?: 0
            map.put(key, key)
        }
        return checksum
    }

    @Benchmark
    open fun linkedMapBaseline(): Int {
        val map = LinkedHashMap<Int, Int>(capacity * 2)
        for (key in 0 ..< capacity) map[key] = key
        var checksum = 0
        for (key in capacity ..< capacity * 8) {
            val hitKey = key - capacity / 2
            val hit = map.remove(hitKey)
            if (hit != null) {
                checksum += hit
                map[hitKey] = hit
            }
            checksum += map.remove(map.keys.first()) ?: 0
            map[key] = key
        }
        return checksum
    }
}
