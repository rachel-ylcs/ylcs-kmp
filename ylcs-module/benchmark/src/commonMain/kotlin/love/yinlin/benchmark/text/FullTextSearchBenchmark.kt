package love.yinlin.benchmark.text

import kotlinx.benchmark.*
import love.yinlin.foundation.text.fts.FullTextSearch
import love.yinlin.foundation.text.fts.SearchMode
import love.yinlin.foundation.text.fts.SearchTokenizer

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class FullTextSearchBenchmark {
    @Param("1000", "5000")
    var documents: Int = 1000

    companion {
        const val QUERY = "brown river"
    }

    private var corpus: List<Pair<String, String>> = []
    private var corpusText: String = ""
    private var index: FullTextSearch<Pair<String, String>> = FullTextSearch([], SearchTokenizer.Default) { [doc, text] -> [doc, text] }

    @Setup
    open fun prepare() {
        corpus = List(documents) { position ->
            "Document $position" to "The quick brown fox number $position jumps over the lazy dog near river $position"
        }
        corpusText = corpus.joinToString(" ") { it.second }
        index = FullTextSearch(corpus, SearchTokenizer.Default) { [doc, text] -> [doc, text] }.prepare()
    }

    @Benchmark
    open fun buildIndex(): Int = FullTextSearch(corpus, SearchTokenizer.Default) { [doc, text] -> [doc, text] }.size

    @Benchmark
    open fun tokenizeCorpus(): Int = SearchTokenizer.Default.tokenize(corpusText).size

    @Benchmark
    open fun searchContains(): Int = index.search(QUERY, SearchMode.Contains).size

    @Benchmark
    open fun searchExact(): Int = index.search(QUERY, SearchMode.Exact).size

    @Benchmark
    open fun searchWholeWord(): Int = index.search(QUERY, SearchMode.WholeWord).size

    @Benchmark
    open fun searchPrefix(): Int = index.search(QUERY, SearchMode.Prefix).size

    @Benchmark
    open fun searchFuzzy(): Int = index.search(QUERY, SearchMode.Fuzzy).size
}
