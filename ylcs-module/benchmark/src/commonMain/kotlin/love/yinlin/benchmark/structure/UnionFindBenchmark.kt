package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.unionfind.UnionFind

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class UnionFindBenchmark {
    @Param("1000", "10000")
    var count: Int = 1000

    private var connectedSet: UnionFind = UnionFind(0)

    @Setup
    open fun prepare() {
        connectedSet = UnionFind(count)
        for (index in 0 ..< count - 1) connectedSet.union(index, index + 1)
    }

    @Benchmark
    open fun unionAll(): Int {
        val set = UnionFind(count)
        for (index in 0 ..< count - 1) set.union(index, index + 1)
        return set.componentCount
    }

    @Benchmark
    open fun findAll(): Int {
        var sum = 0
        for (index in 0 ..< count) sum += connectedSet.find(index)
        return sum
    }

    @Benchmark
    open fun connectedCheck(): Int {
        var matched = 0
        for (index in 0 ..< count) if (connectedSet.connected(index, count - 1)) matched++
        return matched
    }
}
