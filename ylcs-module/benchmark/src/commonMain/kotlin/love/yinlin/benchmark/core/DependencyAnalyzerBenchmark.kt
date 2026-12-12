package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.collection.DependencyAnalyzer

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class DependencyAnalyzerBenchmark {
    @Param("1000", "5000")
    var nodes: Int = 1000

    @Benchmark
    open fun sort(): Int = DependencyAnalyzer(
        0 ..< nodes,
        { it },
        { key ->
            buildList {
                if (key > 0) add(key - 1)
                val half = key / 2
                if (half in 1 ..< key && half != key - 1) add(half)
            }
        },
    ).result.size
}
