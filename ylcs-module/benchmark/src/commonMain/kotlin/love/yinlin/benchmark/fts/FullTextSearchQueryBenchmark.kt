package love.yinlin.benchmark.fts

import kotlinx.benchmark.*
import love.yinlin.foundation.fts.FullTextSearch
import love.yinlin.foundation.fts.SearchMode
import love.yinlin.foundation.fts.SearchTokenizer

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class FullTextSearchQueryBenchmark {
    @Param("Contains", "Exact", "WholeWord", "Prefix", "Fuzzy")
    var modeName: String = "Contains"

    private companion object {
        const val DOCUMENTS = 2000
        const val QUERY = "brown river"
    }

    private var index: FullTextSearch<Pair<String, String>> = FullTextSearch([], SearchTokenizer.Default) { [doc, text] -> [doc, text] }

    @Setup
    open fun prepare() {
        val corpus = List(DOCUMENTS) { position ->
            "Document $position" to "The quick brown fox number $position jumps over the lazy dog near river $position"
        }
        index = FullTextSearch(corpus, SearchTokenizer.Default) { [doc, text] -> [doc, text] }.prepare()
    }

    @Benchmark
    open fun search(): Int = index.search(QUERY, SearchMode.valueOf(modeName)).size
}
