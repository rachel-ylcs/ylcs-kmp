package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.graph.DependencyAnalyzer
import love.yinlin.foundation.structure.graph.DependencyGraph

@State(Scope.Benchmark)
open class DependencyGraphBenchmark {
    @Param("1000", "5000")
    var nodes: Int = 1000

    private lateinit var requires: Array<List<Int>>
    private lateinit var graph: DependencyGraph<Int, Int>
    private lateinit var sparseChain: DependencyGraph<Int, Int>

    @Setup
    open fun prepare() {
        requires = Array(nodes) { key ->
            val half = key / 2
            when {
                key == 0 -> []
                half in 1 ..< key - 1 -> [key - 1, half]
                else -> [key - 1]
            }
        }
        graph = DependencyGraph(0 ..< nodes, { it }, { requires[it] })
        sparseChain = DependencyGraph(0 ..< nodes, { it }, { if (it in 1 .. 32) [it - 1] else [] })
    }

    @Benchmark
    open fun buildAndSort(): Int {
        val analyzer = DependencyAnalyzer(0 ..< nodes, { it }, { requires[it] })
        return analyzer.result.sum() + analyzer.dependenciesMap.size
    }

    @Benchmark
    open fun findAffectedNodes(): Int = graph.transitiveDependents(0).sum()

    @Benchmark
    open fun findSinglePrerequisite(): Int = graph.transitiveDependencies(1).single()

    @Benchmark
    open fun findSparseChain(): Int = sparseChain.transitiveDependencies(32).sum()
}
