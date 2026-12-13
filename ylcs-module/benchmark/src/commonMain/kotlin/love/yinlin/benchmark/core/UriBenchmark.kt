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
        val SOURCE: String = "https://$HOST:8080$PATH?$QUERY"
        val ENCODED_SOURCE: String = "https://$HOST:8080$PATH?$QUERY#section%20%E4%B8%AD%E6%96%87"
        val RAW_SOURCE: String = "$SOURCE#章节 说明"
    }

    private fun create(): Uri = Uri(Scheme("https"), HOST, 8080, PATH, QUERY)

    @Benchmark
    open fun encode(): Int = create().encode().length

    @Benchmark
    open fun params(): Int = create().params.size

    @Benchmark
    open fun parse(): Int = Uri.parse(SOURCE)?.host?.length ?: 0

    @Benchmark
    open fun encodeRaw(): Int = Uri.encodeUri(RAW_SOURCE).length

    @Benchmark
    open fun decodeRaw(): Int = Uri.decodeUri(ENCODED_SOURCE).length
}
