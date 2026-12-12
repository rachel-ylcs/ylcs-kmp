package love.yinlin.benchmark.fts

import kotlinx.benchmark.*
import love.yinlin.foundation.fts.FullTextSearch
import love.yinlin.foundation.fts.SearchTokenizer

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class FullTextSearchIndexBenchmark {
    @Param("1000", "5000")
    var documents: Int = 1000

    private var corpus: List<Pair<String, String>> = []

    @Setup
    open fun prepare() {
        corpus = List(documents) { index ->
            "Document $index" to "The quick brown fox number $index jumps over the lazy dog near river $index"
        }
    }

    @Benchmark
    open fun build(): Int = FullTextSearch(corpus, SearchTokenizer.Default) { [doc, text] -> [doc, text] }.size
}
