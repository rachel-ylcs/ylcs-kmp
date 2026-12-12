package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.uri.Scheme
import love.yinlin.uri.Uri

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class UriBenchmark {
    private companion object {
        const val HOST = "example.com"
        const val PATH = "/api/v1/resources/items"
        val QUERY: String = (0 ..< 16).joinToString("&") { "field$it=value%20$it" }
    }

    private fun create(): Uri = Uri(Scheme("https"), HOST, 8080, PATH, QUERY)

    @Benchmark
    open fun encode(): Int = create().encode().length

    @Benchmark
    open fun params(): Int = create().params.size
}
